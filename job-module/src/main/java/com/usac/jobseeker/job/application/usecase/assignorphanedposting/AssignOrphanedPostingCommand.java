package com.usac.jobseeker.job.application.usecase.assignorphanedposting;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Un operador da gestor a una vacante de empresa que se quedó sin él (BR-JOB-27). */
public record AssignOrphanedPostingCommand(
    AccountId operator, UUID jobPostingId, AccountId assignee) {

  public AssignOrphanedPostingCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(assignee, "assignee");
  }
}
