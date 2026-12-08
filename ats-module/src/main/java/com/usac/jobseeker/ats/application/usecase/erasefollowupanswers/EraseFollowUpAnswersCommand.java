package com.usac.jobseeker.ats.application.usecase.erasefollowupanswers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** La cuenta cuyo perfil se anonimizó. */
public record EraseFollowUpAnswersCommand(AccountId candidate) {

  public EraseFollowUpAnswersCommand {
    Objects.requireNonNull(candidate, "candidate");
  }
}
