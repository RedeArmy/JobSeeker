package com.usac.jobseeker.auth.application.usecase.endorserecruiter;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEndorsementStorePort;
import com.usac.jobseeker.auth.application.support.VerificationBasisStorePort;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Quien avala debe estar
 * verificado por correo o por un operador (un avalado no avala, D22) y el otro debe ser de **su
 * misma empresa**: para quien es de otra, la cuenta no existe (`404`). El tope se hace exacto con
 * un candado por avalista. Retirar un aval deja al avalado para revisión de un operador y no lo
 * suspende (D78).
 */
public class EndorseRecruiterService implements EndorseRecruiterUseCase {

  private static final String USE_CASE = "endorse_recruiter";

  private final FeatureFlagsPort flags;
  private final RecruiterVerificationReadPort verifications;
  private final VerificationBasisStorePort bases;
  private final CompanyStorePort companies;
  private final RecruiterEndorsementStorePort endorsements;
  private final ChangeRecruiterVerificationUseCase change;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final int maxEndorsements;

  @SuppressWarnings({"PMD.ExcessiveParameterList", "java:S107"}) // un puerto por colaborador
  public EndorseRecruiterService(
      FeatureFlagsPort flags,
      RecruiterVerificationReadPort verifications,
      VerificationBasisStorePort bases,
      CompanyStorePort companies,
      RecruiterEndorsementStorePort endorsements,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock,
      int maxEndorsements) {
    this.flags = Objects.requireNonNull(flags, "flags");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.bases = Objects.requireNonNull(bases, "bases");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.endorsements = Objects.requireNonNull(endorsements, "endorsements");
    this.change = Objects.requireNonNull(change, "change");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (maxEndorsements <= 0) {
      throw new IllegalArgumentException("el tope de avales debe ser positivo");
    }
    this.maxEndorsements = maxEndorsements;
  }

  @Override
  @Transactional
  public void execute(EndorseRecruiterCommand command) {
    if (!flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, command.endorser())) {
      throw hidden("disabled");
    }
    if (command.endorser().equals(command.endorsed())) {
      throw refused("SELF");
    }
    UUID company = sharedCompany(command);
    requireCanEndorse(command.endorser());
    Instant now = clock.instant();
    if (command.revoke()) {
      revoke(command, now);
      return;
    }
    RecruiterVerification target =
        verifications
            .findOfActiveRecruiter(command.endorsed())
            .orElseThrow(() -> hidden("not_recruiter"));
    if (target != RecruiterVerification.UNVERIFIED) {
      throw refused("NOT_ENDORSABLE");
    }
    endorsements.lockEndorser(command.endorser());
    if (endorsements.countActiveGivenBy(command.endorser()) >= maxEndorsements) {
      throw refused("LIMIT_REACHED");
    }
    endorsements.activate(command.endorser(), command.endorsed(), now);
    change.execute(
        new ChangeRecruiterVerificationCommand(
            command.endorsed(),
            RecruiterVerification.VERIFIED,
            new VerificationBasis(
                command.endorsed(),
                VerificationKind.COMPANY,
                VerificationMethod.ENDORSEMENT,
                company,
                null,
                command.endorser(),
                false,
                now)));
    audit.append(
        new AuditEntry(
            command.endorser(),
            "RECRUITER_ENDORSED",
            "ACCOUNT",
            command.endorsed().value(),
            Map.of("method", VerificationMethod.ENDORSEMENT.name())));
    metrics.count(USE_CASE, "endorsed");
  }

  private void revoke(EndorseRecruiterCommand command, Instant now) {
    if (!endorsements.revoke(command.endorser(), command.endorsed(), now)) {
      throw hidden("no_endorsement");
    }
    bases.markNeedsReview(command.endorsed());
    audit.append(
        new AuditEntry(
            command.endorser(),
            "RECRUITER_ENDORSEMENT_REVOKED",
            "ACCOUNT",
            command.endorsed().value(),
            Map.of()));
    metrics.count(USE_CASE, "revoked");
  }

  // La empresa de los dos; para quien es de otra la cuenta no existe, igual que una ajena.
  private UUID sharedCompany(EndorseRecruiterCommand command) {
    UUID mine =
        companies
            .liveMembership(command.endorser())
            .filter(CompanyMembership::isActive)
            .map(CompanyMembership::companyId)
            .orElseThrow(() -> hidden("no_company"));
    boolean sameCompany =
        companies
            .liveMembership(command.endorsed())
            .filter(CompanyMembership::isActive)
            .map(m -> mine.equals(m.companyId()))
            .orElse(false);
    if (!sameCompany) {
      throw hidden("other_company");
    }
    return mine;
  }

  // Solo quien está verificado por un operador o por correo; un avalado no avala (D22). Una cuenta
  // verificada antes de las vías nuevas no tiene fila y vale como la de un operador.
  private void requireCanEndorse(AccountId endorser) {
    boolean verified =
        verifications
            .findOfActiveRecruiter(endorser)
            .map(v -> v == RecruiterVerification.VERIFIED)
            .orElse(false);
    boolean allowed =
        verified && bases.find(endorser).map(VerificationBasis::canEndorse).orElse(true);
    if (!allowed) {
      metrics.count(USE_CASE, "cannot_endorse");
      throw new ForbiddenCapabilityException();
    }
  }

  private NotFoundException hidden(String outcome) {
    metrics.count(USE_CASE, outcome);
    return new NotFoundException();
  }

  private ValidationFailedException refused(String code) {
    metrics.count(USE_CASE, code.toLowerCase(java.util.Locale.ROOT));
    return new ValidationFailedException(List.of(new FieldViolation("endorsed", code)));
  }
}
