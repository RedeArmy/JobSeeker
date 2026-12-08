package com.usac.jobseeker.job.domain.model;

import java.util.List;

/**
 * Una pregunta de postulación tal como llega del cliente, sin validar. Con un campo vinculado el
 * tipo puede omitirse, porque lo fija el campo (BR-APPQ-14); `required` sin valor es `false`.
 */
public record ApplicationQuestionDraft(
    QuestionType type,
    String prompt,
    Boolean required,
    List<String> options,
    ProfileField field,
    String fieldParameter,
    MappingSource mappingSource) {}
