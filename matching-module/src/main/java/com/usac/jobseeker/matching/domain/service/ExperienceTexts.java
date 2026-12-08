package com.usac.jobseeker.matching.domain.service;

import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * El texto con que se embebe cada experiencia por separado (TD-038, `tdd/matching-module.md`
 * §15.1): el cargo y la descripción, **sin fechas**, que no dicen nada de la relevancia. Pasa por
 * {@link EmbeddableText#of}, que redacta, así que su *hash* es el del texto realmente enviado.
 */
public final class ExperienceTexts {

  private ExperienceTexts() {}

  public static EmbeddableText of(CandidateSignals.Experience experience) {
    String description = experience.description() == null ? "" : experience.description();
    return EmbeddableText.of(experience.title() + ". " + description);
  }

  /**
   * Las que se embeben: las más recientes primero, hasta el tope. Las demás quedan pendientes y
   * cuentan enteras, que es lo mismo que antes de esta función.
   */
  public static List<CandidateSignals.Experience> embeddable(
      List<CandidateSignals.Experience> experiences, int max) {
    return experiences.stream()
        .sorted(
            Comparator.comparing(
                    CandidateSignals.Experience::startDate,
                    Comparator.nullsLast(Comparator.<LocalDate>reverseOrder()))
                .thenComparing(CandidateSignals.Experience::title))
        .limit(Math.max(0, max))
        .toList();
  }
}
