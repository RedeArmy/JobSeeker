package com.usac.jobseeker.job.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * Una pregunta de postulación tal como llega del cliente, sin validar. Con un campo vinculado el
 * tipo puede omitirse, porque lo fija el campo (BR-APPQ-14); `required` sin valor es `false`. El
 * origen dice de qué bolsa se copió (BR-APPQ-11); sin él, la escribió el reclutador.
 */
public record ApplicationQuestionDraft(
    QuestionType type,
    String prompt,
    Boolean required,
    List<String> options,
    ProfileField field,
    String fieldParameter,
    MappingSource mappingSource,
    QuestionOrigin origin,
    UUID originId) {

  /** Una pregunta escrita en la vacante, sin bolsa de origen. */
  public ApplicationQuestionDraft(
      QuestionType type,
      String prompt,
      Boolean required,
      List<String> options,
      ProfileField field,
      String fieldParameter,
      MappingSource mappingSource) {
    this(type, prompt, required, options, field, fieldParameter, mappingSource, null, null);
  }
}
