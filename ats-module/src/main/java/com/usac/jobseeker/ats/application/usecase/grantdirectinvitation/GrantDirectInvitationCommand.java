package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Invitar a un sugerido, por su perfil opaco, a postular pese a las reglas (BR-ELIG-09). */
public record GrantDirectInvitationCommand(
    AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {

  public GrantDirectInvitationCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
