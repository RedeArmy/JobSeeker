package com.usac.jobseeker.common.domain.error;

import java.util.Objects;

/**
 * Un reclutador no puede iniciar un contacto más (BR-MSG-04 y 06): la cuota del día o el tipo de
 * verificación se lo impiden. El motivo decide el código HTTP.
 */
public final class ContactDeniedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Por qué se niega el contacto. */
  public enum Reason {
    QUOTA_EXCEEDED,
    UNAVAILABLE_NOT_ALLOWED
  }

  private final transient Reason deniedReason;

  public ContactDeniedException(Reason reason) {
    super("contacto denegado: " + Objects.requireNonNull(reason, "reason"));
    this.deniedReason = reason;
  }

  public Reason reason() {
    return deniedReason;
  }
}
