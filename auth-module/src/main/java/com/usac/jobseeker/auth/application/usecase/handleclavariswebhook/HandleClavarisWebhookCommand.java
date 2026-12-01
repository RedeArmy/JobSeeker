package com.usac.jobseeker.auth.application.usecase.handleclavariswebhook;

import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un webhook de Clavaris ya verificado y reducido a identificadores: la carga original trae correo,
 * nombre y teléfono, y se descarta antes de llegar aquí (ADR-0016, decisión 11).
 *
 * @param eventId `Clavaris-Event-Id`, con el que se deduplica
 * @param occurredAt cuándo ocurrió el evento en Clavaris, con el que se ordena
 * @param traceId correlación con el log; puede faltar
 * @param newEmail solo en `account.email_changed`: el correo confirmado. Se aplica en la misma
 *     transacción y no sale de ahí: ni a la bandeja ni a un registro (ADR-0022, decisión 2)
 */
public record HandleClavarisWebhookCommand(
    UUID eventId,
    String eventType,
    AccountId accountId,
    Instant occurredAt,
    String traceId,
    String newEmail) {

  public HandleClavarisWebhookCommand {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(accountId, "accountId");
    Objects.requireNonNull(occurredAt, "occurredAt");
    if (newEmail != null) {
      // Falla aquí, no al aplicarlo: un correo con mala forma se rechaza como cuerpo inválido.
      new ContactEmail(newEmail);
    }
  }

  /** Un evento que no trae correo, que es el caso de todos menos `account.email_changed`. */
  public HandleClavarisWebhookCommand(
      UUID eventId, String eventType, AccountId accountId, Instant occurredAt, String traceId) {
    this(eventId, eventType, accountId, occurredAt, traceId, null);
  }

  // El correo es un dato personal: ningún registro que muestre el comando debe llevarlo.
  @Override
  public String toString() {
    return "HandleClavarisWebhookCommand[eventId="
        + eventId
        + ", eventType="
        + eventType
        + ", accountId="
        + accountId
        + ", occurredAt="
        + occurredAt
        + "]";
  }
}
