package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import java.time.Duration;
import java.util.Objects;

/**
 * Los límites del vector de la consulta (ADR-0023): la búsqueda no puede depender de que el modelo
 * responda, ni quitarle capacidad al cálculo de los vectores guardados.
 *
 * @param neighbours cuántos vecinos se piden
 * @param minSimilarity similitud mínima; sin calibrar (TD-058)
 * @param maxConcurrent consultas al modelo a la vez
 * @param cooldown pausa tras un fallo, para que cada búsqueda no espere el límite de tiempo
 * @param cacheSize vectores de consulta que se recuerdan (paginar repite la consulta)
 * @param instruction lo que el modelo recomienda anteponer a una consulta
 */
public record QuerySearchPolicy(
    int neighbours,
    double minSimilarity,
    int maxConcurrent,
    Duration cooldown,
    int cacheSize,
    String instruction) {
  public QuerySearchPolicy {
    Objects.requireNonNull(cooldown, "cooldown");
    Objects.requireNonNull(instruction, "instruction");
    if (neighbours < 1 || maxConcurrent < 1 || cacheSize < 1) {
      throw new IllegalArgumentException("los límites deben ser positivos");
    }
    if (minSimilarity < 0 || minSimilarity > 1) {
      throw new IllegalArgumentException("la similitud mínima va de 0 a 1");
    }
  }
}
