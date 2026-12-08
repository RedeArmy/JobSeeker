package com.usac.jobseeker.ats.application.usecase.listfollowups;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Las solicitudes de una postulación, para quien la gestiona o para su candidato. */
public record ListFollowUpsQuery(AccountId actor, UUID applicationId) {

  public ListFollowUpsQuery {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
