package com.usac.jobseeker.matching.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * NFR-EVAL-01, la parte que no necesita modelo: el orden de la capa estructurada sobre el conjunto
 * dorado no empeora más de dos puntos respecto a la línea base versionada. Con datos sintéticos:
 * detecta regresiones, no mide la precisión.
 */
class GoldenDatasetRegressionTest {

  private static final double MAX_DROP = 0.02;

  @Test
  void theStructuredRankingDoesNotRegressOnTheGoldenSet() {
    var summary = Evaluation.run(GoldenSet.load(), (vacancy, candidate) -> 0);
    var baseline = GoldenSet.resource("baseline.json").path("structured");

    System.out.printf(
        "Conjunto dorado (capa estructurada): NDCG@10=%.4f P@3=%.4f%n",
        summary.ndcg10(), summary.precision3());

    assertThat(summary.pairs()).hasSize(90);
    assertThat(summary.ndcg10())
        .as("NDCG@10; si el cambio es intencionado, actualiza evaluation/baseline.json")
        .isGreaterThanOrEqualTo(baseline.path("ndcg10").asDouble() - MAX_DROP);
    assertThat(summary.precision3())
        .as("P@3")
        .isGreaterThanOrEqualTo(baseline.path("precision3").asDouble() - MAX_DROP);
  }
}
