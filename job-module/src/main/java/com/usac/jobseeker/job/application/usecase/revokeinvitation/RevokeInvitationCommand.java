package com.usac.jobseeker.job.application.usecase.revokeinvitation;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Objects;
import java.util.UUID;

/** Revocar la invitación vigente de un perfil para una vacante propia (BR-ELIG-13). */
public record RevokeInvitationCommand(
    AccountId owner, JobPostingId jobPostingId, UUID candidateProfileId) {

  public RevokeInvitationCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
