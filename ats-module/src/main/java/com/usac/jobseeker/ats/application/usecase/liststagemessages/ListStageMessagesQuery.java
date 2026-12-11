package com.usac.jobseeker.ats.application.usecase.liststagemessages;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

public record ListStageMessagesQuery(AccountId recruiter, UUID jobPostingId) {

  public ListStageMessagesQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
