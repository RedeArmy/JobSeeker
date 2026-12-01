package com.usac.jobseeker.matching.evaluation;

import java.util.Comparator;
import java.util.List;

/**
 * P@K y NDCG@K de una vacante, con las mismas definiciones que `scripts/eval/matching_eval.py`:
 * relevante es una nota de 2 o más, y la ganancia es 2^nota − 1.
 */
final class RankingMetrics {

  private static final int RELEVANT = 2;

  private RankingMetrics() {}

  static double precisionAt(List<Integer> rankedGrades, int k) {
    return (double) rankedGrades.stream().limit(k).filter(g -> g >= RELEVANT).count() / k;
  }

  /** `NaN` si ninguna nota es positiva: esa vacante no puede puntuar y no cuenta como cero. */
  static double ndcgAt(List<Integer> rankedGrades, int k) {
    double ideal = dcg(rankedGrades.stream().sorted(Comparator.reverseOrder()).toList(), k);
    return ideal == 0 ? Double.NaN : dcg(rankedGrades, k) / ideal;
  }

  private static double dcg(List<Integer> grades, int k) {
    double sum = 0;
    for (int i = 0; i < Math.min(k, grades.size()); i++) {
      sum += (Math.pow(2, grades.get(i)) - 1) / (Math.log(i + 2) / Math.log(2));
    }
    return sum;
  }
}
