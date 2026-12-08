package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.util.List;
import java.util.Map;

/**
 * Puerto de salida: las reglas que incumple cada mostrado, evaluadas por `job` (dueño de las
 * reglas) en una sola llamada para toda la página.
 */
public interface SuggestionEligibilityPort {

  Map<AccountId, SuggestedEligibility> check(
      AccountId recruiter, JobPostingId job, List<AccountId> candidates);
}
