package com.usac.jobseeker.ats.application.usecase.invitecandidate;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Invitar a un candidato de un proceso anterior a una vacante de la empresa nueva (BR-VIS-10). */
public record InviteCandidateCommand(AccountId recruiter, AccountId candidate, UUID jobPostingId) {

  public InviteCandidateCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
