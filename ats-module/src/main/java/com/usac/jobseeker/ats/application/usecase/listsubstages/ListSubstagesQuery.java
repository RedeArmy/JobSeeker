package com.usac.jobseeker.ats.application.usecase.listsubstages;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Los estados internos de una vacante propia. */
public record ListSubstagesQuery(AccountId recruiter, UUID jobPostingId) {

  public ListSubstagesQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
