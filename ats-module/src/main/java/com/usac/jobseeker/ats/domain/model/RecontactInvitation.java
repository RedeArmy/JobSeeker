package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * La invitación a postular: a un candidato de un proceso anterior para una vacante de la empresa
 * nueva (BR-VIS-10), o a un candidato sugerido (BR-VIS-12). Aceptarla es postular: no hay otra
 * forma de que el reclutador vea su contacto.
 */
public record RecontactInvitation(
    UUID id,
    AccountId recruiter,
    AccountId candidate,
    UUID jobPostingId,
    Status status,
    Instant createdAt,
    Origin origin) {

  /** Una invitación de recontacto, el origen que existía antes de BR-VIS-12. */
  public RecontactInvitation(
      UUID id,
      AccountId recruiter,
      AccountId candidate,
      UUID jobPostingId,
      Status status,
      Instant createdAt) {
    this(id, recruiter, candidate, jobPostingId, status, createdAt, Origin.RECONTACT);
  }

  public RecontactInvitation {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(origin, "origin");
  }

  /** De dónde salió: decide qué se comprueba al aceptar. */
  public enum Origin {
    /** Un proceso anterior del reclutador (BR-VIS-10). */
    RECONTACT,
    /** Un candidato que se le mostró como sugerido (BR-VIS-12). */
    SUGGESTION
  }

  public enum Status {
    PENDING,
    ACCEPTED,
    DECLINED
  }
}
