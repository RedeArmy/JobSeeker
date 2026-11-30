package com.usac.jobseeker.auth.application.support;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.domain.event.AccountDeletionStateChanged;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;

/**
 * Lo que sigue a pedir o cancelar la eliminación (BR-ACCT-15, BR-JOB-24 y 25): al pedirla, la
 * cuenta deja de respaldar a otros; en los dos casos se publica el evento con que `job` traspasa o
 * devuelve las vacantes. Dentro de la transacción de quien la llama.
 */
public class DeletionEvents {

  private final BackupLinks links;
  private final DomainEventPublisherPort events;
  private final Supplier<UUID> ids;

  public DeletionEvents(BackupLinks links, DomainEventPublisherPort events, Supplier<UUID> ids) {
    this.links = Objects.requireNonNull(links, "links");
    this.events = Objects.requireNonNull(events, "events");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public void requested(AccountId account, Instant now) {
    links.retireAsBackup(account, now);
    publish(account, AccountDeletionStateChanged.REQUESTED, now);
  }

  public void cancelled(AccountId account, Instant now) {
    publish(account, AccountDeletionStateChanged.CANCELLED, now);
  }

  private void publish(AccountId account, String type, Instant now) {
    events.publish(
        new OutboxEvent(
            ids.get(),
            AccountDeletionStateChanged.AGGREGATE_TYPE,
            account.value(),
            now.toEpochMilli(),
            type,
            FIRST_EVENT_VERSION,
            AccountDeletionStateChanged.payload(account),
            MDC.get("traceId")));
  }
}
