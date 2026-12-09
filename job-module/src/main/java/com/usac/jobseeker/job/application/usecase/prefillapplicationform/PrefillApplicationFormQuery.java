package com.usac.jobseeker.job.application.usecase.prefillapplicationform;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** El formulario de una vacante para un candidato. */
public record PrefillApplicationFormQuery(AccountId candidate, UUID jobPostingId) {

  public PrefillApplicationFormQuery {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
