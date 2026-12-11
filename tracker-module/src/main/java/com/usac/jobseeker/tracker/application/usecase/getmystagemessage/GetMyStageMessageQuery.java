package com.usac.jobseeker.tracker.application.usecase.getmystagemessage;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

public record GetMyStageMessageQuery(AccountId candidate, UUID applicationId) {

  public GetMyStageMessageQuery {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
