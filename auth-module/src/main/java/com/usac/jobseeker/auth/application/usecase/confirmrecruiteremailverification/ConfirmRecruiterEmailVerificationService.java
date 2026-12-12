package com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Toda causa de rechazo
 * responde igual (`404`): quien abre un enlace ajeno, viejo o repetido no aprende nada. Confirmar
 * exige la **sesión de la misma cuenta** a la que se pidió, así que quien solo tiene el correo no
 * verifica a nadie. Una cuenta suspendida no sale de la suspensión por esta vía (ADR-0029).
 */
public class ConfirmRecruiterEmailVerificationService
    implements ConfirmRecruiterEmailVerificationUseCase {

  private static final String USE_CASE = "confirm_recruiter_email_verification";

  private final FeatureFlagsPort flags;
  private final RecruiterEmailTokenPort tokens;
  private final RecruiterEmailChallengeStorePort challenges;
  private final CompanyStorePort companies;
  private final RecruiterVerificationReadPort verifications;
  private final ChangeRecruiterVerificationUseCase change;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  @SuppressWarnings({"PMD.ExcessiveParameterList", "java:S107"}) // un puerto por colaborador
  public ConfirmRecruiterEmailVerificationService(
      FeatureFlagsPort flags,
      RecruiterEmailTokenPort tokens,
      RecruiterEmailChallengeStorePort challenges,
      CompanyStorePort companies,
      RecruiterVerificationReadPort verifications,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.flags = Objects.requireNonNull(flags, "flags");
    this.tokens = Objects.requireNonNull(tokens, "tokens");
    this.challenges = Objects.requireNonNull(challenges, "challenges");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.change = Objects.requireNonNull(change, "change");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public boolean execute(ConfirmRecruiterEmailVerificationCommand command) {
    if (!flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, command.account())) {
      throw rejected("disabled");
    }
    RecruiterEmailTokenPort.Subject subject =
        tokens.verify(command.token()).orElseThrow(() -> rejected("invalid_token"));
    if (!subject.account().equals(command.account())) {
      throw rejected("other_account");
    }
    Instant now = clock.instant();
    RecruiterEmailChallenge challenge =
        challenges
            .findById(subject.challengeId())
            .filter(c -> c.account().equals(command.account()) && c.isLiveAt(now))
            .orElseThrow(() -> rejected("not_live"));
    Optional<CompanyMembership> membership =
        companies
            .liveMembership(command.account())
            .filter(m -> m.isActive() && challenge.companyId().equals(m.companyId()));
    if (membership.isEmpty()) {
      throw rejected("left_company");
    }
    RecruiterVerification current =
        verifications
            .findOfActiveRecruiter(command.account())
            .filter(v -> v != RecruiterVerification.SUSPENDED)
            .orElseThrow(() -> rejected("cannot_verify"));
    // Un solo uso: si otro lo confirmó o venció entre la lectura y aquí, este pierde.
    if (!challenges.markConfirmed(challenge.id())) {
      throw rejected("not_live");
    }
    if (current == RecruiterVerification.VERIFIED) {
      metrics.count(USE_CASE, "already_verified");
      return false;
    }
    change.execute(
        new ChangeRecruiterVerificationCommand(
            command.account(),
            RecruiterVerification.VERIFIED,
            new VerificationBasis(
                command.account(),
                VerificationKind.COMPANY,
                VerificationMethod.CORPORATE_EMAIL,
                challenge.companyId(),
                null,
                null,
                false,
                now)));
    audit.append(
        new AuditEntry(
            command.account(),
            "RECRUITER_VERIFIED_BY_EMAIL",
            "ACCOUNT",
            command.account().value(),
            Map.of("method", VerificationMethod.CORPORATE_EMAIL.name())));
    metrics.count(USE_CASE, "verified");
    return true;
  }

  private NotFoundException rejected(String reason) {
    metrics.count(USE_CASE, reason);
    return new NotFoundException();
  }
}
