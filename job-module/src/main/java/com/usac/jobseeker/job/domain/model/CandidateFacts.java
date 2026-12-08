package com.usac.jobseeker.job.domain.model;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * Lo que las reglas de elegibilidad miran del perfil de un candidato, ya reducido: los datos vienen
 * de `cv` y `job` solo los compara. Un nulo es un dato **no declarado**, que por BR-ELIG-08
 * incumple la regla que lo necesita. No lleva nombre, contacto ni nada que no use una regla
 * (BR-DATA-01).
 *
 * @param yearsOfExperience años sin contar dos veces los periodos que se solapan; nulo si no
 *     declaró ninguna experiencia
 * @param highestCompletedLevel el nivel académico más alto **terminado**
 * @param relocationWillingness nulo solo si no hay perfil de candidato
 * @param salaryMin lo menos que acepta, en su moneda y periodo
 */
public record CandidateFacts(
    String countryOfResidence,
    Set<String> workAuthorizations,
    EducationLevel highestCompletedLevel,
    Double yearsOfExperience,
    WorkModality desiredModality,
    WorkSchedule preferredSchedule,
    Map<String, LanguageProficiency> languages,
    Boolean relocationWillingness,
    BigDecimal salaryMin,
    String salaryCurrency,
    SalaryPeriod salaryPeriod) {

  /** Sin perfil de candidato: ningún dato declarado, así que toda regla activa se incumple. */
  public static final CandidateFacts NONE =
      new CandidateFacts(null, Set.of(), null, null, null, null, Map.of(), null, null, null, null);

  public CandidateFacts {
    workAuthorizations = workAuthorizations == null ? Set.of() : Set.copyOf(workAuthorizations);
    languages = languages == null ? Map.of() : Map.copyOf(languages);
  }
}
