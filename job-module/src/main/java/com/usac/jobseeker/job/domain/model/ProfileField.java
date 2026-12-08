package com.usac.jobseeker.job.domain.model;

/**
 * Los campos del perfil a los que se puede vincular una pregunta (BR-APPQ-03): el mismo catálogo
 * cerrado que las reglas de elegibilidad (ADR-0007). Cada campo fija el formato de la respuesta
 * para que el dato del perfil la pueda prellenar (BR-APPQ-14).
 */
public enum ProfileField {
  YEARS_OF_EXPERIENCE(QuestionType.NUMBER, Parameter.NONE),
  SKILL(QuestionType.YES_NO, Parameter.SKILL),
  LANGUAGE_PROFICIENCY(QuestionType.SINGLE_CHOICE, Parameter.LANGUAGE),
  ACADEMIC_LEVEL(QuestionType.SINGLE_CHOICE, Parameter.NONE),
  DESIRED_MODALITY(QuestionType.MULTIPLE_CHOICE, Parameter.NONE),
  PREFERRED_WORK_SCHEDULE(QuestionType.SINGLE_CHOICE, Parameter.NONE),
  RELOCATION_WILLINGNESS(QuestionType.YES_NO, Parameter.NONE),
  SALARY_EXPECTATION(QuestionType.NUMBER, Parameter.NONE),
  COUNTRY_OF_RESIDENCE(QuestionType.SINGLE_CHOICE, Parameter.NONE),
  WORK_AUTHORIZATION(QuestionType.YES_NO, Parameter.COUNTRY);

  /** Qué completa el reclutador al vincular: el campo solo no dice qué habilidad o qué idioma. */
  public enum Parameter {
    NONE,
    SKILL,
    LANGUAGE,
    COUNTRY
  }

  private final QuestionType fixedType;
  private final Parameter needs;

  ProfileField(QuestionType fixedType, Parameter needs) {
    this.fixedType = fixedType;
    this.needs = needs;
  }

  /** El tipo que toma la pregunta vinculada (BR-APPQ-14). */
  public QuestionType answerType() {
    return fixedType;
  }

  public Parameter parameter() {
    return needs;
  }
}
