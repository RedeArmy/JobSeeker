package com.usac.jobseeker.job.application.usecase.manageapplicationquestions;

import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;

/** Puerto de entrada: reemplaza las preguntas de postulación de una vacante propia. */
public interface ManageApplicationQuestionsUseCase {

  ApplicationQuestionsView execute(ManageApplicationQuestionsCommand command);
}
