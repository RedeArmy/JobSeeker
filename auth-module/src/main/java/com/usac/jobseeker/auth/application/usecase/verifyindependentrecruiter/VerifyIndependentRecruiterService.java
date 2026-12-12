package com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Los mismos controles que la
 * verificación de empresa de un operador (canal oculto a quien no lo es, nadie se verifica a sí
 * mismo, auditoría en la misma transacción), y además: la cuenta no puede pertenecer a una empresa,
 * porque entonces su insignia es la de la empresa (D23, D61).
 */
public class VerifyIndependentRecruiterService implements VerifyIndependentRecruiterUseCase {

  private static final String USE_CASE = "verify_independent_recruiter";

  private final OperatorPolicyPort operators;
  private final FeatureFlagsPort flags;
  private final RecruiterVerificationReadPort verifications;
  private final CompanyStorePort companies;
  private final ChangeRecruiterVerificationUseCase change;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  @SuppressWarnings({"PMD.ExcessiveParameterList", "java:S107"}) // un puerto por colaborador
  public VerifyIndependentRecruiterService(
      OperatorPolicyPort operators,
      FeatureFlagsPort flags,
      RecruiterVerificationReadPort verifications,
      CompanyStorePort companies,
      ChangeRecruiterVerificationUseCase change,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.change = Objects.requireNonNull(change, "change");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public boolean execute(VerifyIndependentRecruiterCommand command) {
    if (!operators.isOperator(command.operator())
        || !flags.isEnabledFor(FeatureFlags.RECRUITER_EMAIL_VERIFICATION, command.operator())) {
      metrics.count(USE_CASE, "hidden");
      throw new NotFoundException();
    }
    if (command.operator().equals(command.target())) {
      throw refused("SELF_REVIEW_FORBIDDEN");
    }
    if (verifications.findOfActiveRecruiter(command.target()).isEmpty()) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    if (companies.liveMembership(command.target()).isPresent()) {
      throw refused("HAS_COMPANY");
    }
    boolean changed =
        change.execute(
            new ChangeRecruiterVerificationCommand(
                command.target(),
                RecruiterVerification.VERIFIED,
                new VerificationBasis(
                    command.target(),
                    VerificationKind.INDEPENDENT,
                    VerificationMethod.INDEPENDENT_OPERATOR,
                    null,
                    command.operator(),
                    null,
                    false,
                    clock.instant())));
    if (changed) {
      audit.append(
          new AuditEntry(
              command.operator(),
              "RECRUITER_VERIFIED_INDEPENDENT",
              "ACCOUNT",
              command.target().value(),
              Map.of("method", VerificationMethod.INDEPENDENT_OPERATOR.name())));
    }
    metrics.count(USE_CASE, changed ? "verified" : "unchanged");
    return changed;
  }

  private ValidationFailedException refused(String code) {
    metrics.count(USE_CASE, code.toLowerCase(java.util.Locale.ROOT));
    return new ValidationFailedException(List.of(new FieldViolation("accountId", code)));
  }
}
