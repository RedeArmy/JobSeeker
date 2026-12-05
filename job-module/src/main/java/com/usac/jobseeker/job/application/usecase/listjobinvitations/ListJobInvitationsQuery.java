package com.usac.jobseeker.job.application.usecase.listjobinvitations;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Objects;

/** Las invitaciones vigentes de una vacante propia. */
public record ListJobInvitationsQuery(AccountId owner, JobPostingId jobPostingId) {

  public ListJobInvitationsQuery {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
