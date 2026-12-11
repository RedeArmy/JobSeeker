package com.usac.jobseeker.ats.application.usecase.getstagemessage;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** El mensaje de la columna en que está **mi** postulación. */
public record GetStageMessageQuery(AccountId candidate, UUID applicationId) {

  public GetStageMessageQuery {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
