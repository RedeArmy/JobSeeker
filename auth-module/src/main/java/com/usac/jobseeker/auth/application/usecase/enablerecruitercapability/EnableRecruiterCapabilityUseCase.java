package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

/** Conceder la capacidad de reclutador a quien la pide (BR-ACCT-09). */
public interface EnableRecruiterCapabilityUseCase {
  EnableRecruiterCapabilityResult execute(EnableRecruiterCapabilityCommand command);
}
