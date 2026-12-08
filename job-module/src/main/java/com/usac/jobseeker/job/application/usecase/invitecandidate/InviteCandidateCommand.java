package com.usac.jobseeker.job.application.usecase.invitecandidate;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Invitar a un candidato a una vacante propia pese a sus reglas (BR-ELIG-09). Lo arma `ats`, que
 * resuelve antes quién hay detrás del perfil sugerido; por eso solo lleva tipos simples (ARCH-04).
 */
public record InviteCandidateCommand(
    AccountId owner, UUID jobPostingId, AccountId candidate, UUID candidateProfileId) {

  public InviteCandidateCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
