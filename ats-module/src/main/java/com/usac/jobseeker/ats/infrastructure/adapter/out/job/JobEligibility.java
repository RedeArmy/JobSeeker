package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.usecase.submitapplication.JobEligibilityPort;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Pregunta a `job` por la elegibilidad con su caso de uso público (ARCH-04) y la traduce a tipos de
 * `ats` y `common`: el tipo de regla y el motivo viajan como nombres estables.
 */
@Component
public class JobEligibility implements JobEligibilityPort {

  private final ValidateJobEligibilityUseCase eligibility;

  public JobEligibility(ValidateJobEligibilityUseCase eligibility) {
    this.eligibility = eligibility;
  }

  @Override
  public Eligibility check(AccountId applicant, UUID jobPostingId) {
    JobEligibilityResult verdict =
        eligibility.execute(new ValidateJobEligibilityQuery(applicant, jobPostingId));
    return new Eligibility(
        verdict.hidden(),
        verdict.unmet().stream().map(u -> new UnmetRule(u.ruleType(), u.reason())).toList());
  }
}
