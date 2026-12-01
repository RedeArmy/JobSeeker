package com.usac.jobseeker.matching.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class RankingMetricsTest {

  @Test
  void precisionCountsOnlyGradesOfTwoOrMore() {
    assertThat(RankingMetrics.precisionAt(List.of(3, 1, 2, 0), 3)).isCloseTo(2.0 / 3, within(1e-9));
    assertThat(RankingMetrics.precisionAt(List.of(3), 5)).isCloseTo(0.2, within(1e-9));
  }

  @Test
  void ndcgIsOneForTheIdealOrderAndLowerWhenTheBestSinks() {
    assertThat(RankingMetrics.ndcgAt(List.of(3, 2, 0), 10)).isEqualTo(1);
    // (0 + 7/log2(3)) / 7
    assertThat(RankingMetrics.ndcgAt(List.of(0, 3), 10)).isCloseTo(0.6309, within(1e-4));
    assertThat(RankingMetrics.ndcgAt(List.of(0, 0), 10)).isNaN();
  }
}
