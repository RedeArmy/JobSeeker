package com.usac.jobseeker.job.domain.model;

import java.util.List;

/**
 * El resultado de evaluar las reglas activas de una vacante para un candidato. Es un filtro
 * binario: no lleva ni altera ningún puntaje (BR-ELIG-06).
 *
 * @param invited si una invitación salta todas las reglas para esta pareja (BR-ELIG-10)
 */
public record EligibilityVerdict(List<EligibilityFailure> failures, boolean invited) {

  public EligibilityVerdict {
    failures = List.copyOf(failures);
  }

  /** Puede postular: no incumple ninguna regla activa, o fue invitado (BR-ELIG-02, BR-ELIG-10). */
  public boolean eligible() {
    return failures.isEmpty();
  }

  /** La vacante no existe para este candidato: incumple una regla que la oculta (BR-ELIG-04). */
  public boolean hidden() {
    return failures.stream().anyMatch(EligibilityFailure::hidesPosting);
  }
}
