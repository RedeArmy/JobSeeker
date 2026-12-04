package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Pedir contacto a un candidato sugerido (BR-VIS-12), señalado por el identificador opaco de su
 * perfil: el reclutador no conoce la cuenta.
 */
public record RequestCandidateContactCommand(
    AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {

  public RequestCandidateContactCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
