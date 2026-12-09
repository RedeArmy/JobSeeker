package com.usac.jobseeker.job.domain.model;

import java.util.List;

/**
 * Una pregunta de la bolsa estándar tal como la escribe un operador, sin validar (BR-APPQ-10). No
 * lleva si es obligatoria ni el parámetro del campo: eso lo decide el reclutador al copiarla.
 */
public record StandardQuestionDraft(
    QuestionCategory category,
    QuestionType type,
    String prompt,
    List<String> options,
    ProfileField field) {}
