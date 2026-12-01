package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Las vacantes publicadas más cercanas en significado a un texto. Lo implementa `matching`, de
 * quien `job` no depende (ADR-0023): por eso vive aquí, en la superficie pública del caso de uso, y
 * solo usa tipos del JDK.
 */
public interface JobSemanticRankingPort {

  /**
   * De la más cercana a la menos. Vacío (el `Optional`) si ahora no se puede saber: la búsqueda
   * sigue solo por texto.
   */
  Optional<List<UUID>> nearest(String text);
}
