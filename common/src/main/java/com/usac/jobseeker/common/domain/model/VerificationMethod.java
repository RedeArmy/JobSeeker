package com.usac.jobseeker.common.domain.model;

/** Cómo llegó una cuenta a estar verificada (ADR-0029 enmienda 1). */
public enum VerificationMethod {
  /** Un operador la verificó como parte de una empresa (la vía original). */
  OPERATOR,
  /** Confirmó un correo del dominio de su empresa aprobada. */
  CORPORATE_EMAIL,
  /** Un colega ya verificado la avaló. */
  ENDORSEMENT,
  /** Un operador revisó su identidad y actividad como independiente. */
  INDEPENDENT_OPERATOR
}
