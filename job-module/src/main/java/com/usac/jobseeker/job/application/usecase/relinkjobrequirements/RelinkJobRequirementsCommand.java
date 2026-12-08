package com.usac.jobseeker.job.application.usecase.relinkjobrequirements;

import java.util.UUID;

/**
 * Re-enlazar una tanda de requisitos de habilidad, por clave (sin `OFFSET`).
 *
 * @param after el último requisito de la tanda anterior; nulo para empezar
 * @param limit cuántos por tanda
 */
public record RelinkJobRequirementsCommand(UUID after, int limit) {

  public RelinkJobRequirementsCommand {
    if (limit <= 0) {
      throw new IllegalArgumentException("limit debe ser positivo");
    }
  }
}
