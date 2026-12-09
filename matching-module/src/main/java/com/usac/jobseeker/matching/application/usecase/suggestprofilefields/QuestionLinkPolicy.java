package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import java.time.Duration;
import java.util.Objects;

/**
 * Los límites de la sugerencia (TDD de job §10.9). `minSimilarity` es provisional por modelo, como
 * los umbrales de experiencia: se calibra con preguntas etiquetadas (TD-064).
 *
 * @param instruction el prefijo de consulta que el modelo espera; las descripciones van sin él
 */
public record QuestionLinkPolicy(
    int maxSuggestions,
    double minSimilarity,
    int maxConcurrent,
    Duration cooldown,
    String instruction) {

  public QuestionLinkPolicy {
    Objects.requireNonNull(cooldown, "cooldown");
    Objects.requireNonNull(instruction, "instruction");
    if (maxSuggestions < 1 || maxConcurrent < 1) {
      throw new IllegalArgumentException("los límites deben ser positivos");
    }
    if (minSimilarity < 0 || minSimilarity > 1) {
      throw new IllegalArgumentException("la similitud mínima va de 0 a 1");
    }
  }
}
