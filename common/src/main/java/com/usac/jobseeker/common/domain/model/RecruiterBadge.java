package com.usac.jobseeker.common.domain.model;

/**
 * La insignia que se ve en el perfil de un reclutador (D43, ADR-0029 enmienda 1). Se deriva de la
 * verificación y de su clase: nunca se guarda por separado, así que no puede contradecirla.
 *
 * <p>Vive en `common` por la misma razón que {@link RecruiterVerification}: la calcula `auth` y la
 * muestran otros módulos, que no pueden nombrar un tipo del dominio de otro (ARCH-04).
 */
public enum RecruiterBadge {
  /** Sin verificar, o suspendido: no hay insignia que mostrar. */
  NONE,
  /** Verificado como parte de una empresa aprobada: *Empresa verificada*. */
  COMPANY,
  /** Un operador revisó su identidad y actividad: *Independiente verificado*. */
  INDEPENDENT
}
