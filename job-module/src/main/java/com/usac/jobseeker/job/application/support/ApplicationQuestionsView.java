package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.List;
import java.util.Objects;

/**
 * Las preguntas de postulación de una vacante con la vacante que las tiene, para su dueño: la
 * versión de la vacante es la que hay que enviar al cambiarlas.
 *
 * @param configurable si la bandera `application-questions` deja cambiarlas a esta cuenta; apagada,
 *     las preguntas ya guardadas se siguen viendo y haciendo al candidato (TDD de job §10.9)
 */
public record ApplicationQuestionsView(
    JobPosting posting, List<ApplicationQuestion> questions, boolean configurable) {

  public ApplicationQuestionsView {
    Objects.requireNonNull(posting, "posting");
    questions = List.copyOf(questions);
  }
}
