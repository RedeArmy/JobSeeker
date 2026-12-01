package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Optional;

/** Puerto de salida de la copia del correo de la cuenta (ADR-0022). */
public interface AccountContactStorePort {

  /**
   * Guarda la dirección si su fuente es **posterior** a la que ya hay (o no hay ninguna): un evento
   * desordenado o repetido no hace nada.
   *
   * @return `true` si cambió la fila
   */
  boolean saveIfNewer(AccountId account, ContactEmail email, boolean verified, Instant occurredAt);

  Optional<Contact> find(AccountId account);

  /** La copia guardada. */
  record Contact(ContactEmail email, boolean verified, Instant sourceOccurredAt) {}
}
