package com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Las invitaciones directas que tiene el candidato de la sesión. */
public record ListMyEligibilityInvitationsQuery(AccountId candidate) {

  public ListMyEligibilityInvitationsQuery {
    Objects.requireNonNull(candidate, "candidate");
  }
}
