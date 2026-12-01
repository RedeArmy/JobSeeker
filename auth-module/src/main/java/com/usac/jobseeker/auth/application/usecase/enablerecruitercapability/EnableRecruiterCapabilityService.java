package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La capacidad se concede al
 * pedirla y queda **sin verificar**: puede crear y publicar con el tope de quien no está verificado
 * (BR-JOB-22), y la confianza la da después un operador (BR-ACCT-10, ADR-0029).
 */
public class EnableRecruiterCapabilityService implements EnableRecruiterCapabilityUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(EnableRecruiterCapabilityService.class);
  private static final String USE_CASE = "enable_recruiter_capability";

  private final RecruiterCapabilityStorePort store;
  private final RecruiterVerificationReadPort verifications;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public EnableRecruiterCapabilityService(
      RecruiterCapabilityStorePort store,
      RecruiterVerificationReadPort verifications,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public EnableRecruiterCapabilityResult execute(EnableRecruiterCapabilityCommand command) {
    boolean changed = store.enableRecruiter(command.account(), clock.instant());
    // Sin capacidad tras intentarlo es una cuenta que no está activa.
    RecruiterVerification verification =
        verifications
            .findOfActiveRecruiter(command.account())
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_active");
                  return new InvalidStateException();
                });
    if (changed) {
      audit.append(
          new AuditEntry(
              command.account(),
              "RECRUITER_CAPABILITY_ENABLED",
              "ACCOUNT",
              command.account().value(),
              Map.of()));
      LOG.info("event=recruiter_capability_enabled Capacidad de reclutador concedida");
    }
    metrics.count(USE_CASE, changed ? "enabled" : "unchanged");
    return new EnableRecruiterCapabilityResult(changed, verification);
  }
}
