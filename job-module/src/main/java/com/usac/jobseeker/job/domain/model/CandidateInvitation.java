package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Una invitación directa a postular pese a las reglas de elegibilidad (BR-ELIG-09 a 13). Salta
 * todas las reglas activas de esa vacante para ese candidato y para nada más (BR-ELIG-10). La
 * guarda el perfil, que es el identificador que conoce el reclutador, y la cuenta, que es la que
 * postula.
 */
public record CandidateInvitation(
    UUID id,
    JobPostingId posting,
    AccountId candidate,
    UUID candidateProfileId,
    AccountId invitedBy,
    Instant createdAt) {

  public CandidateInvitation {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(posting, "posting");
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
    Objects.requireNonNull(invitedBy, "invitedBy");
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
