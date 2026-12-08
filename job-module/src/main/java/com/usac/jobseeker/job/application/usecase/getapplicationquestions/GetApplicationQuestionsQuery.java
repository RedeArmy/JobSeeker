package com.usac.jobseeker.job.application.usecase.getapplicationquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Objects;

/** Las preguntas de una vacante, pedidas por quien dice gestionarla; el dueño sale del token. */
public record GetApplicationQuestionsQuery(AccountId owner, JobPostingId id) {

  public GetApplicationQuestionsQuery {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
  }
}
