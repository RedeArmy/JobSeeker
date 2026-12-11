package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;

/** Lo que toda ruta de `ats` hace con su entrada antes de llamar a un caso de uso. */
final class WebInputs {

  private WebInputs() {}

  /** La identidad sale del token, nunca de la ruta ni del cuerpo. */
  static AccountId caller(Principal principal) {
    // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
    return new AccountId(UUID.fromString(principal.getName()));
  }

  /** Un identificador que no es un UUID no puede existir: se trata como inexistente (404). */
  static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
