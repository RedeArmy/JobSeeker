package com.usac.jobseeker.auth.application.usecase.completeaccountdeletion;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se une a la transacción del
 * lote de `cv`, que anonimiza sus datos justo después: si eso falla, esta marca también se deshace.
 * El evento va en la misma transacción y dispara la cascada a Clavaris fuera de ella (D3).
 */
public class CompleteAccountDeletionService implements CompleteAccountDeletionUseCase {

  private static final String USE_CASE = "complete_account_deletion";

  private final AccountDeletionStorePort accounts;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  private final AuditPort audit;

  public CompleteAccountDeletionService(
      AccountDeletionStorePort accounts,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids,
      AuditPort audit) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.events = Objects.requireNonNull(events, "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public boolean execute(CompleteAccountDeletionCommand command) {
    Instant now = clock.instant();
    if (!accounts.markAnonymized(command.account(), now)) {
      metrics.count(USE_CASE, "skipped");
      return false;
    }
    events.publish(
        new OutboxEvent(
            ids.get(),
            AccountAnonymized.AGGREGATE_TYPE,
            command.account().value(),
            // Como los demás eventos de la cuenta, el instante ordena dentro del agregado.
            now.toEpochMilli(),
            AccountAnonymized.EVENT_TYPE,
            FIRST_EVENT_VERSION,
            AccountAnonymized.payload(command.account()),
            MDC.get("traceId")));
    // Lo hace un proceso: el actor es la propia cuenta y la acción dice qué pasó.
    audit.append(
        new AuditEntry(
            command.account(),
            "ACCOUNT_ANONYMIZED",
            "ACCOUNT",
            command.account().value(),
            Map.of()));
    metrics.count(USE_CASE, "anonymized");
    return true;
  }
}
