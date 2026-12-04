package com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * ¿A quién señala este reclutador con el identificador opaco de un sugerido? (BR-VIS-12). Los
 * identificadores van como UUID porque los usa otro módulo, que no nombra los tipos de `matching`
 * (ARCH-04).
 */
public record ResolveSuggestedCandidateQuery(
    AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {

  public ResolveSuggestedCandidateQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
