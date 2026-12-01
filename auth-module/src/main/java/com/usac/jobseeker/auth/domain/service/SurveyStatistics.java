package com.usac.jobseeker.auth.domain.service;

import java.util.List;

/**
 * El cálculo de las tres métricas de la tesis (tdd/product-measurement.md §5). Cada cifra va con su
 * n y su intervalo del 95 %: con pocas respuestas el intervalo es muy ancho y no se puede declarar
 * cumplida una meta que lo cruza.
 */
public final class SurveyStatistics {

  public static final int SUS_ITEMS = 10;
  private static final double Z = 1.96;
  // Con un solo caso no hay dispersión que estimar.
  private static final int MIN_FOR_SPREAD = 2;
  private static final int PROMOTER = 9;
  private static final int DETRACTOR = 6;

  private SurveyStatistics() {}

  /** Una proporción; sin casos, las cifras son nulas. */
  public record Proportion(int n, int hits, Double rate, Double low, Double high) {}

  /** La media de una puntuación. */
  public record Mean(int n, Double mean, Double deviation, Double low, Double high) {}

  /** El reparto y el NPS, de −100 a 100. */
  public record Nps(
      int n, int promoters, int passives, int detractors, Double score, Double low, Double high) {}

  /** El puntaje SUS de las diez respuestas, de 0 a 100. */
  public static double susScore(List<Integer> answers) {
    if (answers.size() != SUS_ITEMS || answers.stream().anyMatch(a -> a < 1 || a > 5)) {
      throw new IllegalArgumentException("la SUS son diez respuestas de 1 a 5");
    }
    int sum = 0;
    for (int i = 0; i < SUS_ITEMS; i++) {
      // Las afirmaciones impares son positivas y las pares, negativas.
      sum += i % 2 == 0 ? answers.get(i) - 1 : 5 - answers.get(i);
    }
    return sum * 2.5;
  }

  /** Con el intervalo de Wilson, que se comporta bien con pocos casos y cerca de 0 o de 1. */
  public static Proportion proportion(int hits, int n) {
    if (n == 0) {
      return new Proportion(0, 0, null, null, null);
    }
    double p = (double) hits / n;
    double z2 = Z * Z;
    double centre = p + z2 / (2 * n);
    double margin = Z * Math.sqrt(p * (1 - p) / n + z2 / (4.0 * n * n));
    double scale = 1 + z2 / n;
    return new Proportion(n, hits, p, (centre - margin) / scale, (centre + margin) / scale);
  }

  public static Mean mean(List<Double> values) {
    int n = values.size();
    if (n == 0) {
      return new Mean(0, null, null, null, null);
    }
    double mean = values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    if (n < MIN_FOR_SPREAD) {
      return new Mean(1, mean, null, null, null);
    }
    double squares = values.stream().mapToDouble(v -> (v - mean) * (v - mean)).sum();
    double deviation = Math.sqrt(squares / (n - 1));
    double margin = Z * deviation / Math.sqrt(n);
    return new Mean(n, mean, deviation, mean - margin, mean + margin);
  }

  public static Nps nps(List<Integer> scores) {
    int n = scores.size();
    int promoters = (int) scores.stream().filter(s -> s >= PROMOTER).count();
    int detractors = (int) scores.stream().filter(s -> s <= DETRACTOR).count();
    int passives = n - promoters - detractors;
    if (n == 0) {
      return new Nps(0, 0, 0, 0, null, null, null);
    }
    double up = (double) promoters / n;
    double down = (double) detractors / n;
    double score = (up - down) * 100;
    double margin = Z * Math.sqrt((up + down - (up - down) * (up - down)) / n) * 100;
    return new Nps(
        n,
        promoters,
        passives,
        detractors,
        score,
        Math.max(-100, score - margin),
        Math.min(100, score + margin));
  }
}
