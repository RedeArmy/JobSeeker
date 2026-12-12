package com.usac.jobseeker.cv.domain.model;

import java.util.List;

/**
 * Los tres estados de disponibilidad del candidato (BR-CAND-04, ADR-0030 enmienda 1): una señal de
 * intención, distinta de la compatibilidad, que ordena sugerencias y avisa pero nunca altera el
 * puntaje ni excluye a nadie. `OPEN` es el inicial.
 *
 * <p>`UNSET` no es un estado que la persona elija: es lo que ve quien el candidato excluyó
 * (BR-VIS-06) y lo que queda guardado tras anonimizar. Por eso no se ofrece en la pantalla.
 */
public enum AvailabilityStatus {
  ACTIVELY_LOOKING,
  OPEN,
  UNAVAILABLE,
  UNSET;

  /** Los estados que una persona puede declarar. */
  public static List<AvailabilityStatus> declarable() {
    return List.of(ACTIVELY_LOOKING, OPEN, UNAVAILABLE);
  }
}
