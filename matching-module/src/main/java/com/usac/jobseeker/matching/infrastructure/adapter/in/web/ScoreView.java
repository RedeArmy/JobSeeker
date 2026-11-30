package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import com.usac.jobseeker.matching.domain.model.DimensionScore;
import java.util.List;

/**
 * Un puntaje listo para pintar (BR-MATCH-02): nunca el número sin su desglose, y nunca el coseno
 * bruto (ADR-0017).
 *
 * @param preliminary sin calibración, el porcentaje no es una probabilidad (ADR-0030)
 */
record ScoreView(
    String overall,
    boolean preliminary,
    String completeness,
    String semantic,
    String alpha,
    List<Row> dimensions) {

  /** Una fila del desglose. */
  record Row(String name, String status, String score, String weight, String explanation) {}

  static ScoreView of(CompatibilityScore score, boolean ownProfile) {
    var breakdown = score.breakdown();
    return new ScoreView(
        Math.round(score.overall()) + " %",
        !score.calibrated(),
        percent(breakdown.completeness()),
        percent(breakdown.semantic()),
        percent(breakdown.alpha()),
        breakdown.dimensions().stream().map(d -> row(d, ownProfile)).toList());
  }

  // Solo una dimensión comparada tiene número: las demás se excluyen y se renormaliza (ADR-0017).
  private static Row row(DimensionScore d, boolean ownProfile) {
    return new Row(
        MatchingLabels.dimension(d.dimension()),
        MatchingLabels.status(d.status(), ownProfile),
        d.included() ? percent(d.score()) : "—",
        percent(d.weight()),
        d.explanation());
  }

  private static String percent(double fraction) {
    return Math.round(fraction * 100) + " %";
  }
}
