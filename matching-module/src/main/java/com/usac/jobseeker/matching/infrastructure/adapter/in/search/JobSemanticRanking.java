package com.usac.jobseeker.matching.infrastructure.adapter.in.search;

import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSemanticRankingPort;
import com.usac.jobseeker.matching.application.usecase.rankjobsbyquery.RankJobsByQueryQuery;
import com.usac.jobseeker.matching.application.usecase.rankjobsbyquery.RankJobsByQueryUseCase;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * La parte semántica que la búsqueda de `job` pide (ADR-0023). Un fallo del modelo ya lo absorbe el
 * caso de uso y uno de la base al buscar vecinos se absorbe aquí: la búsqueda sigue por texto.
 */
// Se registra por exploración, como los controladores: la configuración no puede nombrar tipos de
// otro módulo (ARCH-04).
@Component
public class JobSemanticRanking implements JobSemanticRankingPort {

  private static final Logger LOG = LoggerFactory.getLogger(JobSemanticRanking.class);

  private final RankJobsByQueryUseCase rank;

  public JobSemanticRanking(RankJobsByQueryUseCase rank) {
    this.rank = Objects.requireNonNull(rank, "rank");
  }

  @Override
  public Optional<List<UUID>> nearest(String text) {
    try {
      var result = rank.execute(new RankJobsByQueryQuery(text));
      return result.available() ? Optional.of(result.jobs()) : Optional.empty();
    } catch (DataAccessException failure) {
      LOG.warn("event=semantic_ranking_failed La búsqueda sigue solo por texto", failure);
      return Optional.empty();
    }
  }
}
