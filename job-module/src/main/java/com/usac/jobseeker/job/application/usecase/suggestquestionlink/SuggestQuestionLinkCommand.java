package com.usac.jobseeker.job.application.usecase.suggestquestionlink;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** El texto de una pregunta para la que el reclutador pide un vínculo sugerido. */
public record SuggestQuestionLinkCommand(AccountId recruiter, String prompt) {

  public SuggestQuestionLinkCommand {
    Objects.requireNonNull(recruiter, "recruiter");
  }
}
