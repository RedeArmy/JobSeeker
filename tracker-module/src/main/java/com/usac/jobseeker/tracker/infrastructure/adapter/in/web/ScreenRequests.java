package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;

/**
 * Lectura de la petición común a los controladores del módulo: quién llama y qué identificador
 * llega en la ruta. Vive en un solo lugar para que todos traten igual un valor mal formado.
 */
final class ScreenRequests {

  private ScreenRequests() {}

  // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
  static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  // Un identificador que no es un UUID no puede existir: se responde como no encontrado.
  static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
