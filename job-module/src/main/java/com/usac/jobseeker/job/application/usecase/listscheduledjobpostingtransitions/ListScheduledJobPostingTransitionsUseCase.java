package com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.util.List;

/** Las programaciones recientes de una vacante propia, de la más próxima a la más antigua. */
public interface ListScheduledJobPostingTransitionsUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la bandera está apagada o
   *     la vacante no es suya
   */
  List<ScheduledTransition> execute(AccountId owner, JobPostingId id);
}
