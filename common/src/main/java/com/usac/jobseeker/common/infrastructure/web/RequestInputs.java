package com.usac.jobseeker.common.infrastructure.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;

/**
 * Lo que toda ruta web hace con su entrada antes de llamar a un caso de uso, en un solo lugar para
 * que cada módulo no repita su copia. Solo usa el JDK y tipos de `common` (ARCH-11).
 */
public final class RequestInputs {

  private RequestInputs() {}

  /** La identidad sale del token, nunca de la ruta ni del cuerpo. */
  public static AccountId caller(Principal principal) {
    // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
    return new AccountId(UUID.fromString(principal.getName()));
  }

  /** Un identificador que no es un UUID no puede existir: se trata como inexistente (404). */
  public static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
