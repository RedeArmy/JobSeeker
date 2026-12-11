package com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition;

import com.usac.jobseeker.job.domain.model.ScheduledTransition;

/** Programa una transición de estado de una vacante propia (BR-JOB-12, 15, 19 y 20). */
public interface ScheduleJobPostingTransitionUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la bandera está apagada o
   *     la vacante no es suya
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException si el par, la fecha o
   *     el orden de la cadena no valen
   */
  ScheduledTransition execute(ScheduleJobPostingTransitionCommand command);
}
