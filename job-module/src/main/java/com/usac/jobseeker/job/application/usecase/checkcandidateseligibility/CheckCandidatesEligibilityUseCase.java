package com.usac.jobseeker.job.application.usecase.checkcandidateseligibility;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import java.util.Map;

/**
 * Puerto de entrada, interno (BR-ELIG-12): el desglose de reglas incumplidas de los candidatos que
 * se le sugieren al dueño, antes de decidir si invita. Lo consume `matching`, que ya decidió que
 * esos candidatos le corresponden; la elegibilidad nunca cambia su puntaje (BR-ELIG-06).
 */
public interface CheckCandidatesEligibilityUseCase {

  Map<AccountId, JobEligibilityResult> execute(CheckCandidatesEligibilityQuery query);
}
