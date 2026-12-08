package com.usac.jobseeker.job.application.usecase.getapplicationquestions;

import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;

/** Puerto de entrada: las preguntas de postulación de una vacante propia, para editarlas. */
public interface GetApplicationQuestionsUseCase {

  ApplicationQuestionsView execute(GetApplicationQuestionsQuery query);
}
