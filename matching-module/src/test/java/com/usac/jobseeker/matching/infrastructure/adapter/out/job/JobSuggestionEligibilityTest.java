package com.usac.jobseeker.matching.infrastructure.adapter.out.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestedEligibility;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-ELIG-12: de `job` llegan, por sugerido, la invitación y los tipos de regla incumplidos. */
class JobSuggestionEligibilityTest {

  @Test
  void eachCandidateKeepsItsInvitationAndUnmetRuleTypesInOrder() {
    AccountId recruiter = new AccountId(UUID.randomUUID());
    AccountId fits = new AccountId(UUID.randomUUID());
    AccountId abroad = new AccountId(UUID.randomUUID());
    JobPostingId job = new JobPostingId(UUID.randomUUID());
    var adapter =
        new JobSuggestionEligibility(
            query -> {
              assertThat(query)
                  .isEqualTo(
                      new CheckCandidatesEligibilityQuery(
                          recruiter, job.value(), List.of(fits, abroad)));
              var results = new LinkedHashMap<AccountId, JobEligibilityResult>();
              results.put(fits, new JobEligibilityResult(false, List.of()));
              results.put(
                  abroad,
                  new JobEligibilityResult(
                      true,
                      List.of(
                          new JobEligibilityResult.Unmet(
                              0, "COUNTRY_OF_RESIDENCE", "NOT_MET", true),
                          new JobEligibilityResult.Unmet(1, "MODALITY", "MISSING_DATA", false))));
              return results;
            });

    var found = adapter.check(recruiter, job, List.of(fits, abroad));

    assertThat(found)
        .containsEntry(fits, SuggestedEligibility.ELIGIBLE)
        .containsEntry(
            abroad, new SuggestedEligibility(true, List.of("COUNTRY_OF_RESIDENCE", "MODALITY")));
  }
}
