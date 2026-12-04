package com.usac.jobseeker.ats.application.usecase.listmyinvitations;

import java.time.Instant;
import java.util.UUID;

/**
 * Una invitación pendiente, como la ve el candidato. `origin` es `RECONTACT` (un proceso anterior,
 * BR-VIS-10) o `SUGGESTION` (salió entre los sugeridos de la vacante, BR-VIS-12); va como texto
 * porque otro módulo no nombra los tipos del dominio de `ats` (ARCH-04).
 */
public record Invitation(UUID invitationId, UUID jobPostingId, Instant createdAt, String origin) {

  /** Una invitación de recontacto, el único origen antes de BR-VIS-12. */
  public Invitation(UUID invitationId, UUID jobPostingId, Instant createdAt) {
    this(invitationId, jobPostingId, createdAt, "RECONTACT");
  }
}
