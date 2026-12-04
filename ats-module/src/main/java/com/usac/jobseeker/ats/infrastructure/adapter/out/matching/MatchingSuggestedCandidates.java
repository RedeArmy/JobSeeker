package com.usac.jobseeker.ats.infrastructure.adapter.out.matching;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.SuggestedCandidatePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate.ResolveSuggestedCandidateQuery;
import com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate.ResolveSuggestedCandidateUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Quién hay detrás de un sugerido, por el caso de uso público de `matching` (ARCH-04). */
@Component
public class MatchingSuggestedCandidates implements SuggestedCandidatePort {

  private final ResolveSuggestedCandidateUseCase matching;

  public MatchingSuggestedCandidates(ResolveSuggestedCandidateUseCase resolve) {
    this.matching = resolve;
  }

  @Override
  public AccountId resolve(AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {
    return matching.execute(
        new ResolveSuggestedCandidateQuery(recruiter, jobPostingId, candidateProfileId));
  }
}
