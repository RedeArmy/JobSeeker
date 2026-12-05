package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;

/**
 * Puerto de salida: si una pareja (candidato, vacante) tiene una invitación vigente (BR-ELIG-10).
 */
public interface InvitationLookupPort {

  boolean isInvited(JobPostingId posting, AccountId candidate);
}
