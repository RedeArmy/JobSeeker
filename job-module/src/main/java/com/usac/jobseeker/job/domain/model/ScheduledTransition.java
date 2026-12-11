package com.usac.jobseeker.job.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un cambio de estado de una vacante que su dueño programó para una fecha (BR-JOB-12). Es una
 * entidad hija del agregado `JobPosting`: solo se valida junto con las demás pendientes de la misma
 * vacante (`ScheduledTransitions`).
 *
 * @param skipReason solo si está omitida: por qué no se ejecutó (BR-JOB-16, BR-JOB-29)
 * @param resolvedAt cuándo se ejecutó, canceló u omitió
 */
public record ScheduledTransition(
    UUID id,
    JobPostingId jobPostingId,
    JobStatus from,
    JobStatus to,
    Instant scheduledAt,
    ScheduleState state,
    SkipReason skipReason,
    Instant createdAt,
    Instant resolvedAt) {

  /** Por qué una programación se omitió: siempre un código fijo, nunca un texto. */
  public enum SkipReason {
    POSTING_GONE,
    EXPIRED,
    STATE_CHANGED,
    PUBLISHING_DENIED,
    OWNER_NOT_RECRUITER,
    REQUIRED_TO_PUBLISH
  }

  public ScheduledTransition {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(scheduledAt, "scheduledAt");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(createdAt, "createdAt");
    if ((state == ScheduleState.SKIPPED) != (skipReason != null)) {
      throw new IllegalArgumentException("solo una omitida tiene motivo, y toda omitida");
    }
  }

  public boolean isPending() {
    return state == ScheduleState.PENDING;
  }

  /** Una programación nueva, pendiente y sin resolver. */
  public static ScheduledTransition pending(
      UUID id,
      JobPostingId posting,
      JobStatus from,
      JobStatus to,
      Instant scheduledAt,
      Instant now) {
    return new ScheduledTransition(
        id, posting, from, to, scheduledAt, ScheduleState.PENDING, null, now, null);
  }
}
