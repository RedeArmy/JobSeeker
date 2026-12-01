package com.usac.jobseeker.auth.application.usecase.recordactivity;

import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

public record RecordActivityCommand(AccountId account, ActivityCategory category) {
  public RecordActivityCommand {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(category, "category");
  }
}
