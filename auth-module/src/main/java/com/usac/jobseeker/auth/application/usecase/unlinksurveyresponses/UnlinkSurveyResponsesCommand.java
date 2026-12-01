package com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

public record UnlinkSurveyResponsesCommand(AccountId account) {
  public UnlinkSurveyResponsesCommand {
    Objects.requireNonNull(account, "account");
  }
}
