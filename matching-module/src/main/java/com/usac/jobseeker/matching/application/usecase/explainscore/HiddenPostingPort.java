package com.usac.jobseeker.matching.application.usecase.explainscore;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;

/** Si `job` le oculta la vacante a ese candidato (ADR-0035): entonces tampoco hay puntaje. */
public interface HiddenPostingPort {

  boolean isHidden(AccountId candidate, JobPostingId job);
}
