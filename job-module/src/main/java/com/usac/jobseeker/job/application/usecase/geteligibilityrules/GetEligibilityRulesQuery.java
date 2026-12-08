package com.usac.jobseeker.job.application.usecase.geteligibilityrules;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Objects;

/** Las reglas de una vacante, pedidas por quien dice gestionarla; el dueño sale del token. */
public record GetEligibilityRulesQuery(AccountId owner, JobPostingId id) {

  public GetEligibilityRulesQuery {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
  }
}
