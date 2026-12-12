package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un intento de verificar al reclutador con un correo de su empresa. La dirección existe solo
 * mientras hace falta para enviar el correo; después, y cuando el desafío termina, `address` es
 * nulo y la fila no guarda ningún dato personal.
 */
public record RecruiterEmailChallenge(
    UUID id,
    AccountId account,
    UUID companyId,
    String address,
    Status status,
    Instant sentAt,
    Instant createdAt,
    Instant expiresAt) {

  public enum Status {
    PENDING,
    CONFIRMED,
    EXPIRED,
    SUPERSEDED
  }

  public RecruiterEmailChallenge {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(companyId, "companyId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
    if ((address != null) != (status == Status.PENDING && sentAt == null)) {
      throw new IllegalArgumentException("la dirección solo existe hasta enviar el correo");
    }
  }

  public static RecruiterEmailChallenge open(
      UUID id, AccountId account, UUID companyId, String address, Instant now, Instant expiresAt) {
    return new RecruiterEmailChallenge(
        id,
        account,
        companyId,
        Objects.requireNonNull(address, "address"),
        Status.PENDING,
        null,
        now,
        expiresAt);
  }

  public boolean isPending() {
    return status == Status.PENDING;
  }

  /** Vigente: pendiente y sin vencer. */
  public boolean isLiveAt(Instant now) {
    return isPending() && now.isBefore(expiresAt);
  }

  @Override
  public String toString() {
    // La dirección es un dato personal y no va a un log (BR-DATA-01).
    return "RecruiterEmailChallenge[" + status + "]";
  }
}
