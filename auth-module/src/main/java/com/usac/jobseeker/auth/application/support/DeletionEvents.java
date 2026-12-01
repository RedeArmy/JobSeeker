package com.usac.jobseeker.auth.application.support;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.domain.event.AccountDeletionStateChanged;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Map;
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

  private final AuditPort audit;

  public DeletionEvents(
      BackupLinks links, DomainEventPublisherPort events, Supplier<UUID> ids, AuditPort audit) {
    this.links = Objects.requireNonNull(links, "links");
    this.events = Objects.requireNonNull(events, "events");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  public void requested(AccountId account, Instant now) {
    links.retireAsBackup(account, now);
    publish(account, AccountDeletionStateChanged.REQUESTED, now);
    writeAudit(account, "ACCOUNT_DELETION_REQUESTED");
  }

  public void cancelled(AccountId account, Instant now) {
    publish(account, AccountDeletionStateChanged.CANCELLED, now);
    writeAudit(account, "ACCOUNT_DELETION_CANCELLED");
  }

  // REQ-P-04: la pide o la cancela la propia cuenta.
  private void writeAudit(AccountId account, String action) {
    audit.append(new AuditEntry(account, action, "ACCOUNT", account.value(), Map.of()));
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
