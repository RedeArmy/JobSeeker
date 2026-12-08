package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Una pregunta guardada para reutilizarla en otras vacantes (BR-APPQ-12). Vive en la bolsa de una
 * empresa o, sin ella, en la bolsa personal de quien la guardó. Lleva la pregunta completa (si es
 * obligatoria y el parámetro del campo incluidos) pero nunca un origen: al copiarla, la copia de la
 * vacante recuerda esta pregunta (BR-APPQ-11).
 *
 * @param companyId la empresa dueña, o vacío en la bolsa personal
 * @param owner quien la guardó
 * @param version para el *compare-and-set* de quien la edita
 */
public record SavedQuestion(
    UUID id,
    Optional<UUID> companyId,
    AccountId owner,
    ApplicationQuestion question,
    long version) {

  public SavedQuestion {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(companyId, "companyId");
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(question, "question");
    if (question.origin() != null) {
      throw new IllegalArgumentException("una pregunta guardada no tiene origen");
    }
  }

  /** La copia para una vacante: la pregunta tal como se guardó, recordando de dónde vino. */
  public ApplicationQuestionDraft copy() {
    return new ApplicationQuestionDraft(
        question.field() == null ? question.type() : null,
        question.prompt(),
        question.required(),
        question.options().isEmpty() ? null : question.options(),
        question.field(),
        question.fieldParameter(),
        question.mappingSource(),
        QuestionOrigin.SAVED,
        id);
  }
}
