package com.usac.jobseeker.job.domain.service;

import com.usac.jobseeker.common.domain.rules.SkillNames;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/**
 * El valor que el perfil da a una pregunta vinculada (BR-APPQ-05, tabla del TDD de job §10.9). Es
 * una función pura para que el formulario y el envío den siempre lo mismo: `ats` compara la
 * respuesta con este valor para decidir su origen. Vacío si el perfil no tiene el dato, y entonces
 * la pregunta se hace como si no tuviera vínculo (BR-APPQ-07).
 *
 * <p>Los valores salen con la forma normalizada de una respuesta: un texto, `true`/`false`, un
 * número sin ceros sobrantes o los códigos de las opciones.
 */
public final class AnswerPrefiller {

  private static final String YES = "true";
  private static final String NO = "false";

  private AnswerPrefiller() {}

  /**
   * @param salary el rango de la vacante: la expectativa solo se prellena en su moneda y periodo
   *     (BR-MATCH-10), nunca convertida
   */
  public static List<String> prefill(
      ApplicationQuestion question, CandidateFacts facts, SalaryRange salary) {
    if (!question.linked()) {
      return List.of();
    }
    String parameter = question.fieldParameter();
    return switch (question.field()) {
      case YEARS_OF_EXPERIENCE ->
          facts.yearsOfExperience() == null ? List.of() : List.of(years(facts.yearsOfExperience()));
      // Solo el sí: no haberla declarado no dice que no la tenga, así que se pregunta.
      case SKILL -> facts.skills().contains(SkillNames.key(parameter)) ? List.of(YES) : List.of();
      case LANGUAGE_PROFICIENCY -> language(facts, parameter);
      case ACADEMIC_LEVEL -> name(facts.highestCompletedLevel());
      case DESIRED_MODALITY -> name(facts.desiredModality());
      case PREFERRED_WORK_SCHEDULE -> name(facts.preferredSchedule());
      case RELOCATION_WILLINGNESS -> relocation(facts.relocationWillingness());
      case SALARY_EXPECTATION -> salary(facts, salary);
      case COUNTRY_OF_RESIDENCE ->
          facts.countryOfResidence() == null ? List.of() : List.of(facts.countryOfResidence());
      // Como la regla de elegibilidad: las autorizaciones declaradas son la lista completa.
      case WORK_AUTHORIZATION -> authorization(facts.workAuthorizations(), parameter);
    };
  }

  private static List<String> relocation(Boolean willing) {
    if (willing == null) {
      return List.of();
    }
    return List.of(willing.booleanValue() ? YES : NO);
  }

  private static List<String> authorization(
      java.util.Collection<String> declared, String parameter) {
    if (declared.isEmpty()) {
      return List.of();
    }
    return List.of(declared.contains(parameter.toUpperCase(Locale.ROOT)) ? YES : NO);
  }

  // Un decimal basta para una respuesta y evita mostrar 3.4567 años.
  private static String years(double years) {
    return BigDecimal.valueOf(years)
        .setScale(1, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString();
  }

  private static List<String> language(CandidateFacts facts, String language) {
    LanguageProficiency level = facts.languages().get(language.toLowerCase(Locale.ROOT));
    return name(level);
  }

  private static List<String> salary(CandidateFacts facts, SalaryRange salary) {
    if (salary == null
        || facts.salaryMin() == null
        || !salary.currency().equals(facts.salaryCurrency())
        || salary.period() != facts.salaryPeriod()) {
      return List.of();
    }
    return List.of(facts.salaryMin().stripTrailingZeros().toPlainString());
  }

  private static List<String> name(Enum<?> value) {
    return value == null ? List.of() : List.of(value.name());
  }
}
