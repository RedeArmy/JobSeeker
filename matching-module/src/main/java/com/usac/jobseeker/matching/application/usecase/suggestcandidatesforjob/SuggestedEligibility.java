package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import java.util.List;

/**
 * Qué reglas de elegibilidad de la vacante incumple un sugerido (BR-ELIG-12), para que el
 * reclutador decida si lo invita pese a ellas. Es un dato aparte: nunca entra en el puntaje
 * (BR-ELIG-06).
 *
 * @param invited ya tiene una invitación directa vigente, que salta todas las reglas
 * @param unmetRules los tipos de regla incumplidos (`COUNTRY_OF_RESIDENCE`, …), en el orden de la
 *     vacante
 */
public record SuggestedEligibility(boolean invited, List<String> unmetRules) {

  /** Sin reglas incumplidas ni invitación. */
  public static final SuggestedEligibility ELIGIBLE = new SuggestedEligibility(false, List.of());

  public SuggestedEligibility {
    unmetRules = List.copyOf(unmetRules);
  }

  public boolean eligible() {
    return unmetRules.isEmpty();
  }
}
