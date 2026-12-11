package com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.UUID;

/** Cancela una transición programada pendiente cuando el dueño quiera (BR-JOB-18). */
public interface CancelScheduledJobPostingTransitionUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la bandera está apagada, la
   *     vacante no es suya o la programación no existe o ya no está pendiente
   */
  void execute(Command command);

  /** La vacante y la programación a cancelar. */
  record Command(AccountId owner, JobPostingId id, UUID scheduleId) {}
}
