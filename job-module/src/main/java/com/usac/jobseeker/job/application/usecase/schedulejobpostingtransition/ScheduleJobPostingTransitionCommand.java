package com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Instant;
import java.util.Objects;

/** Programa que una vacante pase de `from` a `to` en `scheduledAt` (BR-JOB-12). */
public record ScheduleJobPostingTransitionCommand(
    AccountId owner, JobPostingId id, JobStatus from, JobStatus to, Instant scheduledAt) {

  public ScheduleJobPostingTransitionCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(scheduledAt, "scheduledAt");
  }
}
