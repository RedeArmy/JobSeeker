package com.usac.jobseeker.matching.infrastructure.adapter.in.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.matching.application.usecase.rankjobsbyquery.RankJobsByQueryResult;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

/** Lo que `job` recibe: los vecinos, o nada, y nunca un fallo (ADR-0023). */
class JobSemanticRankingTest {

  @Test
  void theNeighboursArePassedOnAndWhenThereAreNoneToKnowNothingIs() {
    UUID job = UUID.randomUUID();

    assertThat(
            new JobSemanticRanking(q -> new RankJobsByQueryResult(true, List.of(job)))
                .nearest("java"))
        .contains(List.of(job));
    assertThat(
            new JobSemanticRanking(q -> new RankJobsByQueryResult(false, List.of()))
                .nearest("java"))
        .isEmpty();
  }

  @Test
  void aDatabaseFailureLeavesTheSearchByText() {
    var ranking =
        new JobSemanticRanking(
            q -> {
              throw new DataAccessResourceFailureException("sin base");
            });

    assertThat(ranking.nearest("java")).isEmpty();
  }
}
