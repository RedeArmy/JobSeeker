package com.usac.jobseeker.job.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Una regla de elegibilidad de la vacante (BR-ELIG-01 a 08): un filtro binario, evaluado antes y
 * fuera del score, que nunca lo altera (BR-ELIG-06). Cada tipo usa sus propios criterios y el resto
 * va nulo o vacío; el constructor lo exige, de modo que una regla mal formada no existe y no puede
 * romper la evaluación al postular (TDD de job §6).
 *
 * @param countries `COUNTRY_OF_RESIDENCE`: los países admitidos, en mayúsculas
 * @param country `WORK_AUTHORIZATION`: el país donde debe poder trabajar
 * @param minLevel `ACADEMIC_LEVEL`: el nivel mínimo terminado
 * @param minYears `YEARS_OF_EXPERIENCE`: los años mínimos
 * @param modalities `MODALITY`: las modalidades que acepta la vacante
 * @param schedule `AVAILABILITY_SCHEDULE`: la jornada exigida
 * @param language `LANGUAGE_PROFICIENCY`: el código del idioma
 * @param minProficiency `LANGUAGE_PROFICIENCY`: el nivel mínimo
 * @param maxAmount `SALARY_EXPECTATION`: lo más que la vacante puede pagar
 * @param currency `SALARY_EXPECTATION`: la moneda del tope (BR-MATCH-10)
 * @param period `SALARY_EXPECTATION`: el periodo del tope
 */
public record EligibilityRule(
    EligibilityRuleType type,
    boolean hideIfNotEligible,
    boolean active,
    List<String> countries,
    String country,
    EducationLevel minLevel,
    Integer minYears,
    List<WorkModality> modalities,
    WorkSchedule schedule,
    String language,
    LanguageProficiency minProficiency,
    BigDecimal maxAmount,
    String currency,
    SalaryPeriod period) {

  public static final int YEARS_MAX = 60;

  public EligibilityRule {
    Objects.requireNonNull(type, "type");
    countries = countries == null ? List.of() : List.copyOf(countries);
    modalities = modalities == null ? List.of() : List.copyOf(modalities);
    boolean salaryAbsent = maxAmount == null && currency == null && period == null;
    boolean languageAbsent = language == null && minProficiency == null;
    boolean othersAbsent =
        switch (type) {
          case COUNTRY_OF_RESIDENCE ->
              country == null
                  && minLevel == null
                  && minYears == null
                  && modalities.isEmpty()
                  && schedule == null;
          case WORK_AUTHORIZATION ->
              countries.isEmpty()
                  && minLevel == null
                  && minYears == null
                  && modalities.isEmpty()
                  && schedule == null;
          case ACADEMIC_LEVEL ->
              countries.isEmpty()
                  && country == null
                  && minYears == null
                  && modalities.isEmpty()
                  && schedule == null;
          case YEARS_OF_EXPERIENCE ->
              countries.isEmpty()
                  && country == null
                  && minLevel == null
                  && modalities.isEmpty()
                  && schedule == null;
          case MODALITY ->
              countries.isEmpty()
                  && country == null
                  && minLevel == null
                  && minYears == null
                  && schedule == null;
          case AVAILABILITY_SCHEDULE ->
              countries.isEmpty()
                  && country == null
                  && minLevel == null
                  && minYears == null
                  && modalities.isEmpty();
          case LANGUAGE_PROFICIENCY, RELOCATION_WILLINGNESS, SALARY_EXPECTATION ->
              countries.isEmpty()
                  && country == null
                  && minLevel == null
                  && minYears == null
                  && modalities.isEmpty()
                  && schedule == null;
        };
    boolean ownPresent =
        switch (type) {
          case COUNTRY_OF_RESIDENCE -> !countries.isEmpty();
          case WORK_AUTHORIZATION -> country != null;
          case ACADEMIC_LEVEL -> minLevel != null;
          case YEARS_OF_EXPERIENCE -> minYears != null && minYears >= 1 && minYears <= YEARS_MAX;
          case MODALITY -> !modalities.isEmpty();
          case AVAILABILITY_SCHEDULE -> schedule != null;
          case LANGUAGE_PROFICIENCY -> language != null && minProficiency != null;
          case RELOCATION_WILLINGNESS -> true;
          case SALARY_EXPECTATION ->
              maxAmount != null && maxAmount.signum() > 0 && currency != null && period != null;
        };
    boolean languageOk = type == EligibilityRuleType.LANGUAGE_PROFICIENCY || languageAbsent;
    boolean salaryOk = type == EligibilityRuleType.SALARY_EXPECTATION || salaryAbsent;
    // Lo que cada tipo exige y lo que no puede traer: un criterio ajeno sería ignorado en silencio.
    if (!(othersAbsent && ownPresent && languageOk && salaryOk)) {
      throw new IllegalArgumentException("la regla no es coherente con su tipo");
    }
  }
}
