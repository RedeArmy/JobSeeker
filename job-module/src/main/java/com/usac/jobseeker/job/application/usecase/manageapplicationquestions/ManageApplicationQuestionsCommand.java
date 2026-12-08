package com.usac.jobseeker.job.application.usecase.manageapplicationquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Reemplazar el formulario de postulación de una vacante propia. Añadir, cambiar, reordenar y
 * quitar es enviar el conjunto que debe quedar, como con las reglas: se valida como un todo.
 */
public record ManageApplicationQuestionsCommand(
    AccountId owner,
    JobPostingId id,
    long expectedVersion,
    List<ApplicationQuestionDraft> questions) {

  public ManageApplicationQuestionsCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
    // Admite nulos dentro de la lista: la validación del conjunto dice qué posición falta (400).
    questions =
        questions == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(questions));
    JobChange.requireValidVersion(expectedVersion);
  }
}
