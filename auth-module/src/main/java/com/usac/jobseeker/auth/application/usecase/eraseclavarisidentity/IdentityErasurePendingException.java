package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

/** La identidad aún no consta como borrada en Clavaris: la bandeja debe reintentar (D3, D4). */
public final class IdentityErasurePendingException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public IdentityErasurePendingException(IdentityErasurePort.Outcome outcome) {
    super("La identidad sigue pendiente de borrar en Clavaris: " + outcome);
  }
}
