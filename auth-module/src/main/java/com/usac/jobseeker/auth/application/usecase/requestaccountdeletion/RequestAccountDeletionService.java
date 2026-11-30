package com.usac.jobseeker.auth.application.usecase.requestaccountdeletion;

import com.usac.jobseeker.auth.application.support.AccountDeletionPolicy;
import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.application.support.DeletionEvents;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-DATA-04: la eliminación
 * no es inmediata; la cuenta queda suspendida (no actúa ni se descubre) con sus datos intactos
 * durante el plazo, y un login interactivo la cancela. Solo una cuenta activa llega aquí: la cadena
 * ya rechazó a una pendiente, así que perder el *compare-and-set* es una carrera.
 */
public class RequestAccountDeletionService implements RequestAccountDeletionUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(RequestAccountDeletionService.class);
  private static final String USE_CASE = "request_account_deletion";

  private final AccountDeletionStorePort accounts;
  private final AccountDeletionPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final DeletionEvents events;

  public RequestAccountDeletionService(
      AccountDeletionStorePort accounts,
      AccountDeletionPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock,
      DeletionEvents events) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.events = Objects.requireNonNull(events, "events");
  }

  @Override
  @Transactional
  public DeletionScheduled execute(RequestAccountDeletionCommand command) {
    Instant now = clock.instant();
    Instant scheduled = now.plus(policy.gracePeriod());
    if (!accounts.markPendingDeletion(command.account(), now, scheduled)) {
      metrics.count(USE_CASE, "stale");
      throw new StaleStateException();
    }
    events.requested(command.account(), now);
    metrics.count(USE_CASE, "requested");
    LOG.info(
        "event=account_deletion_requested graceDays={} Eliminación de cuenta solicitada",
        policy.gracePeriodDays());
    return new DeletionScheduled(now, scheduled);
  }
}
