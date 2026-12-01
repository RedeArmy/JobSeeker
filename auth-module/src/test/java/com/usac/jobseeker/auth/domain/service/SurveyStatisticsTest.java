package com.usac.jobseeker.auth.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** El cálculo de las métricas de la tesis, contra valores calculados a mano. */
class SurveyStatisticsTest {

  @Test
  void theSusScoreFollowsTheStandardScoring() {
    assertThat(SurveyStatistics.susScore(List.of(5, 1, 5, 1, 5, 1, 5, 1, 5, 1))).isEqualTo(100);
    assertThat(SurveyStatistics.susScore(List.of(1, 5, 1, 5, 1, 5, 1, 5, 1, 5))).isZero();
    assertThat(SurveyStatistics.susScore(Collections.nCopies(10, 3))).isEqualTo(50);
    assertThat(SurveyStatistics.susScore(List.of(4, 2, 4, 2, 4, 2, 4, 2, 4, 2))).isEqualTo(75);
    var short9 = Collections.nCopies(9, 3);
    assertThatThrownBy(() -> SurveyStatistics.susScore(short9))
        .isInstanceOf(IllegalArgumentException.class);
    var outOfRange = Collections.nCopies(10, 6);
    assertThatThrownBy(() -> SurveyStatistics.susScore(outOfRange))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aProportionComesWithItsWilsonInterval() {
    var p = SurveyStatistics.proportion(18, 30);

    assertThat(p.rate()).isEqualTo(0.6);
    assertThat(p.low()).isCloseTo(0.4232, within(0.001));
    assertThat(p.high()).isCloseTo(0.7541, within(0.001));
    assertThat(SurveyStatistics.proportion(0, 0).rate()).isNull();
    assertThat(SurveyStatistics.proportion(0, 5).low()).isCloseTo(0, within(1e-9));
  }

  @Test
  void aMeanHasADeviationAndAnIntervalOnlyFromTwoValues() {
    var m = SurveyStatistics.mean(List.of(70.0, 80.0, 90.0));

    assertThat(m.mean()).isEqualTo(80);
    assertThat(m.deviation()).isEqualTo(10);
    assertThat(m.low()).isCloseTo(68.68, within(0.01));
    assertThat(m.high()).isCloseTo(91.32, within(0.01));
    assertThat(SurveyStatistics.mean(List.of(70.0)).low()).isNull();
    assertThat(SurveyStatistics.mean(List.of()).mean()).isNull();
  }

  @Test
  void theNpsIsPromotersMinusDetractorsAndItsIntervalStaysInRange() {
    var n = SurveyStatistics.nps(List.of(10, 9, 9, 8, 7, 6, 0, 10, 9, 3));

    assertThat(n.promoters()).isEqualTo(5);
    assertThat(n.passives()).isEqualTo(2);
    assertThat(n.detractors()).isEqualTo(3);
    assertThat(n.score()).isCloseTo(20, within(1e-9));
    assertThat(n.low()).isCloseTo(-34.02, within(0.1));
    assertThat(n.high()).isCloseTo(74.02, within(0.1));
    assertThat(SurveyStatistics.nps(List.of(10)).high()).isEqualTo(100);
    assertThat(SurveyStatistics.nps(List.of()).score()).isNull();
  }
}
