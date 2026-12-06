package com.usac.jobseeker.matching.infrastructure.adapter.out.job;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityUseCase;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestedEligibility;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestionEligibilityPort;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Las reglas incumplidas de los sugeridos, por el caso de uso de `job` (ARCH-04, BR-ELIG-12). */
@Component
public class JobSuggestionEligibility implements SuggestionEligibilityPort {

  private final CheckCandidatesEligibilityUseCase evaluation;

  public JobSuggestionEligibility(CheckCandidatesEligibilityUseCase check) {
    this.evaluation = check;
  }

  @Override
  public Map<AccountId, SuggestedEligibility> check(
      AccountId recruiter, JobPostingId job, List<AccountId> candidates) {
    Map<AccountId, SuggestedEligibility> out = new LinkedHashMap<>();
    evaluation
        .execute(new CheckCandidatesEligibilityQuery(recruiter, job.value(), candidates))
        .forEach((account, result) -> out.put(account, of(result)));
    return out;
  }

  private static SuggestedEligibility of(JobEligibilityResult result) {
    return new SuggestedEligibility(
        result.invited(),
        result.unmet().stream().map(JobEligibilityResult.Unmet::ruleType).toList());
  }
}
