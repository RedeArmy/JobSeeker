package com.usac.jobseeker.common.domain.rules;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.UUID;

/**
 * Lo que se hace con un identificador que llega de fuera. Uno que no es un UUID no puede ser de
 * nada guardado, así que se responde igual que a uno inexistente y no se confirma ninguna forma.
 */
public final class IdentifierRules {

  private IdentifierRules() {}

  /** El UUID, o {@link NotFoundException} si falta o no se puede leer. */
  public static UUID uuidOrNotFound(String raw) {
    if (raw == null) {
      throw new NotFoundException();
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
