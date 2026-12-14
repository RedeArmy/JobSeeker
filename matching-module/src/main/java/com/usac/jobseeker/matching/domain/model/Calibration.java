package com.usac.jobseeker.matching.domain.model;

import java.util.Objects;

/**
 * Lleva el coseno crudo a [0, 1] con una función monótona (ADR-0017, decisión 5). El coseno de un
 * modelo de embeddings no es un porcentaje: sus valores reales se concentran en una banda estrecha
 * y mostrarlos tal cual engañaría. Los parámetros son **por modelo** y salen de pares etiquetados
 * (sigmoide de Platt); hasta que el protocolo de 300 pares los produzca no hay calibración, el
 * puntaje se marca **no calibrado** y no sirve para medir la precisión.
 *
 * @param model el modelo de embeddings al que pertenecen los parámetros (ADR-0018)
 * @param kind sin calibrar, o sigmoide de Platt
 * @param a pendiente de Platt; debe ser positiva para que la función sea monótona
 * @param b desplazamiento de Platt
 * @param experienceLow coseno experiencia-vacante por debajo del cual una experiencia no cuenta
 *     (TD-038, `tdd/matching-module.md` §15.2); también es por modelo
 * @param experienceHigh coseno por encima del cual una experiencia cuenta entera
 * @param experienceRelated coseno entre dos experiencias a partir del cual son el mismo rol o uno
 *     relacionado y sus tiempos simultáneos se suman (ADR-0035 D53); ante la duda, distintas
 */
public record Calibration(
    String model,
    Kind kind,
    double a,
    double b,
    double experienceLow,
    double experienceHigh,
    double experienceRelated) {

  /** Provisionales para `qwen3-embedding:0.6b` (doc 08 §4.3) hasta el protocolo de 300 pares. */
  public static final double DEFAULT_EXPERIENCE_LOW = 0.40;

  public static final double DEFAULT_EXPERIENCE_HIGH = 0.65;

  public static final double DEFAULT_EXPERIENCE_RELATED = 0.75;

  public enum Kind {
    UNCALIBRATED,
    PLATT
  }

  public Calibration {
    Objects.requireNonNull(model, "model");
    Objects.requireNonNull(kind, "kind");
    if (kind == Kind.PLATT && !(a > 0 && Double.isFinite(a) && Double.isFinite(b))) {
      throw new IllegalArgumentException("Platt necesita una pendiente positiva y finita");
    }
    // Negado para que un NaN también se rechace.
    if (!(experienceLow >= -1 && experienceLow < experienceHigh && experienceHigh <= 1)) {
      throw new IllegalArgumentException("los umbrales de experiencia deben cumplir bajo < alto");
    }
    if (!(experienceRelated > -1 && experienceRelated <= 1)) {
      throw new IllegalArgumentException("el umbral de puestos relacionados no es un coseno");
    }
  }

  /** Con el umbral de puestos relacionados provisional. */
  public Calibration(
      String model, Kind kind, double a, double b, double experienceLow, double experienceHigh) {
    this(model, kind, a, b, experienceLow, experienceHigh, DEFAULT_EXPERIENCE_RELATED);
  }

  /** Con los umbrales de experiencia provisionales. */
  public Calibration(String model, Kind kind, double a, double b) {
    this(model, kind, a, b, DEFAULT_EXPERIENCE_LOW, DEFAULT_EXPERIENCE_HIGH);
  }

  /**
   * Sin parámetros ajustados: se usa el coseno acotado a [0, 1] y el puntaje se marca no calibrado.
   */
  public static Calibration uncalibrated(String model) {
    return new Calibration(model, Kind.UNCALIBRATED, 0, 0);
  }

  public boolean calibrated() {
    return kind == Kind.PLATT;
  }

  public double apply(double cosine) {
    if (Double.isNaN(cosine)) {
      throw new IllegalArgumentException("el coseno no es un número");
    }
    if (kind == Kind.UNCALIBRATED) {
      return Math.clamp(cosine, 0.0, 1.0);
    }
    return 1.0 / (1.0 + Math.exp(-(a * cosine + b)));
  }

  /**
   * Cuánto cuentan los años de una experiencia según su afinidad con la vacante, en [0, 1]: lineal
   * entre los dos umbrales (TD-038).
   */
  public double experienceWeight(double cosine) {
    if (Double.isNaN(cosine)) {
      throw new IllegalArgumentException("el coseno no es un número");
    }
    return Math.clamp((cosine - experienceLow) / (experienceHigh - experienceLow), 0.0, 1.0);
  }

  /** Si dos experiencias con ese coseno se tratan como relacionadas. */
  public boolean relatedExperiences(double cosine) {
    return cosine >= experienceRelated;
  }

  public String hash() {
    return Weights.sha256(
        model
            + "|"
            + kind
            + "|"
            + a
            + "|"
            + b
            + "|"
            + experienceLow
            + "|"
            + experienceHigh
            + "|"
            + experienceRelated);
  }
}
