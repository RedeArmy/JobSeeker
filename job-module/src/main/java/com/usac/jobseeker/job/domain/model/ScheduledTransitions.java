package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Las reglas de una programación nueva frente a las pendientes de su misma vacante (BR-JOB-12, 14,
 * 15, 19, 20 y 29). Es una función pura: la dueña de la lista es la vacante, y el caso de uso solo
 * la llama dentro de la transacción que ya tiene el candado de esa vacante.
 */
public final class ScheduledTransitions {

  /** El catálogo programable (BR-JOB-12): nunca `ARCHIVED` (BR-JOB-14) ni `DRAFT`. */
  private static final Set<Pair> CATALOG =
      Set.of(
          new Pair(JobStatus.DRAFT, JobStatus.PUBLISHED),
          new Pair(JobStatus.PUBLISHED, JobStatus.CLOSED),
          new Pair(JobStatus.CLOSED, JobStatus.PUBLISHED),
          new Pair(JobStatus.ARCHIVED, JobStatus.DELETED));

  /** Cuánto antes de la fecha deja de poder programarse: una fecha casi presente no es futura. */
  public static final Duration MIN_LEAD = Duration.ofSeconds(60);

  private static final String SCHEDULED_AT = "scheduledAt";

  private ScheduledTransitions() {}

  private record Pair(JobStatus from, JobStatus to) {}

  /** Lo que hay que hacer para programar: cancelar las reemplazadas e insertar la nueva. */
  public record Plan(List<UUID> toCancel, ScheduledTransition toInsert) {
    public Plan {
      toCancel = List.copyOf(toCancel);
    }
  }

  /** Si el par existe en el catálogo programable. */
  public static boolean isSchedulable(JobStatus from, JobStatus to) {
    return CATALOG.contains(new Pair(from, to));
  }

  /**
   * @param pending las pendientes de la vacante
   * @param horizon cuánto hacia adelante se acepta una fecha
   * @throws ValidationFailedException `INVALID_PAIR`, `SCHEDULE_PAST`, `SCHEDULE_TOO_FAR` o
   *     `CHAIN_ORDER`
   */
  public static Plan plan(
      ScheduledTransition candidate,
      List<ScheduledTransition> pending,
      Instant now,
      Duration horizon) {
    List<FieldViolation> violations = new ArrayList<>();
    if (!isSchedulable(candidate.from(), candidate.to())) {
      violations.add(new FieldViolation("transition", "INVALID_PAIR"));
    }
    if (candidate.scheduledAt().isBefore(now.plus(MIN_LEAD))) {
      violations.add(new FieldViolation(SCHEDULED_AT, "SCHEDULE_PAST"));
    }
    if (candidate.scheduledAt().isAfter(now.plus(horizon))) {
      violations.add(new FieldViolation(SCHEDULED_AT, "SCHEDULE_TOO_FAR"));
    }
    // BR-JOB-15: una pendiente hacia el mismo destino se reemplaza; las demás son la cadena.
    List<UUID> replaced = new ArrayList<>();
    List<ScheduledTransition> others = new ArrayList<>();
    for (ScheduledTransition existing : pending) {
      if (existing.to() == candidate.to()) {
        replaced.add(existing.id());
      } else {
        others.add(existing);
      }
    }
    if (breaksAChain(candidate, others)) {
      violations.add(new FieldViolation(SCHEDULED_AT, "CHAIN_ORDER"));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new Plan(replaced, candidate);
  }

  // BR-JOB-20: si el destino de una es el origen de otra, la primera va antes.
  private static boolean breaksAChain(
      ScheduledTransition candidate, List<ScheduledTransition> others) {
    for (ScheduledTransition other : others) {
      boolean candidateFirst = candidate.to() == other.from();
      boolean otherFirst = other.to() == candidate.from();
      if (candidateFirst && !candidate.scheduledAt().isBefore(other.scheduledAt())) {
        return true;
      }
      if (otherFirst && !other.scheduledAt().isBefore(candidate.scheduledAt())) {
        return true;
      }
    }
    return false;
  }
}
