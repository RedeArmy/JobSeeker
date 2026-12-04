package com.usac.jobseeker.auth.application.usecase.recordaccountcontact;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;

/**
 * El correo con el que la cuenta acaba de iniciar sesión, tal como lo declara Clavaris en el
 * `id_token`. `email` puede faltar (no se pidió el scope o la cuenta no tiene). Su `toString` no lo
 * muestra (BR-DATA-01).
 */
public record RecordAccountContactCommand(
    AccountId account, String email, boolean verified, Instant occurredAt) {

  public RecordAccountContactCommand {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(occurredAt, "occurredAt");
  }

  @Override
  public String toString() {
    return "RecordAccountContactCommand[account=" + account + ", verified=" + verified + "]";
  }
}
