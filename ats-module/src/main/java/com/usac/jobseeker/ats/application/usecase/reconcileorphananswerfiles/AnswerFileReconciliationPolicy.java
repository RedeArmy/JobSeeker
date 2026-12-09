package com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles;

import java.time.Duration;
import java.util.Objects;

/**
 * Los límites de la reconciliación (ADR-0021 §2), configurables.
 *
 * @param grace edad mínima de un archivo sin usar o de un objeto sin fila para tocarlo: una subida
 *     o un formulario a medias no deben perderse
 * @param deleteLimit más objetos huérfanos que esto en una pasada es una anomalía: no se borra nada
 * @param expiredBatch filas sin usar vencidas que se quitan por pasada
 */
public record AnswerFileReconciliationPolicy(
    Duration grace, int pageSize, int scanLimit, int deleteLimit, int expiredBatch) {

  public AnswerFileReconciliationPolicy {
    Objects.requireNonNull(grace, "grace");
    if (grace.compareTo(Duration.ofHours(1)) < 0) {
      throw new IllegalArgumentException(
          "La espera antes de juzgar un archivo no baja de una hora: una subida lenta no es"
              + " huérfana");
    }
    if (pageSize < 1 || scanLimit < 1 || deleteLimit < 1 || expiredBatch < 1) {
      throw new IllegalArgumentException("Los límites deben ser positivos");
    }
  }
}
