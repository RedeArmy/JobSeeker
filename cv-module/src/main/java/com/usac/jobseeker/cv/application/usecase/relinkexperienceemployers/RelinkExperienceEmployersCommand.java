package com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers;

import java.util.UUID;

/**
 * Re-enlazar una tanda de experiencias, por clave (sin `OFFSET`).
 *
 * @param after la última fila de la tanda anterior; nula para empezar
 * @param limit cuántas filas por tanda
 */
public record RelinkExperienceEmployersCommand(UUID after, int limit) {

  public RelinkExperienceEmployersCommand {
    if (limit <= 0) {
      throw new IllegalArgumentException("limit debe ser positivo");
    }
  }
}
