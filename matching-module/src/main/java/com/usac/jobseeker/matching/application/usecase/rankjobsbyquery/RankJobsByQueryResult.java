package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import java.util.List;
import java.util.UUID;

/**
 * Las vacantes publicadas más cercanas en significado, de la más a la menos cercana.
 *
 * @param available falso si ahora no se puede calcular el vector de la consulta
 */
public record RankJobsByQueryResult(boolean available, List<UUID> jobs) {
  public RankJobsByQueryResult {
    jobs = List.copyOf(jobs);
  }

  static RankJobsByQueryResult unavailable() {
    return new RankJobsByQueryResult(false, List.of());
  }
}
