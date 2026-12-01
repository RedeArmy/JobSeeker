package com.usac.jobseeker.auth.application.usecase.dismisssurvey;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

public record DismissSurveyCommand(AccountId account) {
  public DismissSurveyCommand {
    Objects.requireNonNull(account, "account");
  }
}
