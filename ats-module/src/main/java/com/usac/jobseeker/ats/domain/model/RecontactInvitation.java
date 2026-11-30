package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * La invitación a un candidato de un proceso anterior para una vacante de la empresa nueva
 * (BR-VIS-10). Aceptarla es postular: no hay otra forma de que el reclutador vea su contacto.
 */
public record RecontactInvitation(
    UUID id,
    AccountId recruiter,
    AccountId candidate,
    UUID jobPostingId,
    Status status,
    Instant createdAt) {

  public RecontactInvitation {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  public enum Status {
    PENDING,
    ACCEPTED,
    DECLINED
  }
}
