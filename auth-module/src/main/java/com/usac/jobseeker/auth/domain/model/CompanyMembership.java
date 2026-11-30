package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * La solicitud o pertenencia viva de un reclutador a una empresa (BR-ACCT-12).
 *
 * @param companyId la empresa; nulo mientras un operador no la aprueba
 * @param companyName el nombre pedido
 */
public record CompanyMembership(
    AccountId account, UUID companyId, String companyName, Status status, Instant requestedAt) {

  public CompanyMembership {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(companyName, "companyName");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(requestedAt, "requestedAt");
  }

  public boolean isActive() {
    return status == Status.ACTIVE;
  }

  /** Los estados vivos; los terminados (`ENDED`, `REJECTED`) solo quedan en el historial. */
  public enum Status {
    PENDING,
    ACTIVE
  }
}
