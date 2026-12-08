package com.usac.jobseeker.cv.application.usecase.relinkcandidateskills;

import java.util.UUID;

/**
 * Re-enlazar una tanda de habilidades guardadas, por clave (sin `OFFSET`).
 *
 * @param after la última fila de la tanda anterior; nula para empezar
 * @param limit cuántas filas por tanda
 */
public record RelinkCandidateSkillsCommand(UUID after, int limit) {

  public RelinkCandidateSkillsCommand {
    if (limit <= 0) {
      throw new IllegalArgumentException("limit debe ser positivo");
    }
  }
}
