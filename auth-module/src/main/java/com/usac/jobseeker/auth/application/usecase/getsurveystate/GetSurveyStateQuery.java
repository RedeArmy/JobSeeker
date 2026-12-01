package com.usac.jobseeker.auth.application.usecase.getsurveystate;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

public record GetSurveyStateQuery(AccountId account) {
  public GetSurveyStateQuery {
    Objects.requireNonNull(account, "account");
  }
}
