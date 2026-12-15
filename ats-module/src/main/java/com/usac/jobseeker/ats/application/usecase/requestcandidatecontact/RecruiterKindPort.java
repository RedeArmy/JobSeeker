package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de salida: si quien contacta está verificado como independiente y no por una empresa. */
public interface RecruiterKindPort {

  boolean isIndependent(AccountId recruiter);
}
