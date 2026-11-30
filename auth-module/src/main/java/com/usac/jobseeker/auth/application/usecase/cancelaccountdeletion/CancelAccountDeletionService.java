package com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.application.support.DeletionEvents;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Lo llama el login web en
 * cada inicio de sesión (D2 de tdd/account-lifecycle.md): para una cuenta sin eliminación pendiente
 * no cambia nada. Vencido el plazo ya no cancela: la cuenta espera al lote y sigue rechazada,
 * porque el titular tuvo todo el plazo para arrepentirse.
 */
public class CancelAccountDeletionService implements CancelAccountDeletionUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(CancelAccountDeletionService.class);
  private static final String USE_CASE = "cancel_account_deletion";

  private final AccountDeletionStorePort accounts;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final DeletionEvents events;

  public CancelAccountDeletionService(
      AccountDeletionStorePort accounts,
      UseCaseMetricsPort metrics,
      Clock clock,
      DeletionEvents events) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.events = Objects.requireNonNull(events, "events");
  }

  @Override
  @Transactional
  public boolean execute(CancelAccountDeletionCommand command) {
    Instant now = clock.instant();
    if (!accounts.cancelPendingDeletion(command.account(), now)) {
      return false;
    }
    events.cancelled(command.account(), now);
    metrics.count(USE_CASE, "cancelled");
    LOG.info("event=account_deletion_cancelled Eliminación de cuenta cancelada al iniciar sesión");
    return true;
  }
}
