package com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.PublishingGate;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobRequirements;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.domain.model.ScheduledTransition.SkipReason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una pasada es una sola
 * transacción: las filas se toman con `SKIP LOCKED` y se resuelven dentro de ella, así que una
 * caída a la mitad no deja una programación ejecutada sin resolver ni al revés.
 *
 * <p>Nunca fuerza (BR-JOB-16): si el estado ya no es el esperado, si la cuenta ya no puede publicar
 * o si venció (BR-JOB-29), se omite. La bandera apagada y una escritura simultánea no omiten: dejan
 * la pendiente para la pasada siguiente.
 */
public class ExecuteScheduledJobPostingTransitionsService
    implements ExecuteScheduledJobPostingTransitionsUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(ExecuteScheduledJobPostingTransitionsService.class);
  private static final String USE_CASE = "execute_scheduled_job_posting_transitions";
  private static final String SKIPPED_NOTICE = "SCHEDULED_TRANSITION_SKIPPED";

  private final ScheduledTransitionStorePort schedules;
  private final JobPostingStorePort postings;
  private final JobChange change;
  private final PublishingGate gate;
  private final CapabilityPort capabilities;
  private final FeatureFlagsPort flags;
  private final SuccessionPort notices;
  private final AuditPort audit;
  private final Clock clock;
  private final Duration maxLateness;
  private final int batchSize;

  @SuppressWarnings({
    "PMD.ExcessiveParameterList",
    "java:S107"
  }) // un puerto por colaborador, sin fachada propia
  public ExecuteScheduledJobPostingTransitionsService(
      ScheduledTransitionStorePort schedules,
      JobPostingStorePort postings,
      JobChange change,
      PublishingGate gate,
      CapabilityPort capabilities,
      FeatureFlagsPort flags,
      SuccessionPort notices,
      AuditPort audit,
      Clock clock,
      Duration maxLateness,
      int batchSize) {
    this.schedules = Objects.requireNonNull(schedules, "schedules");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.change = Objects.requireNonNull(change, "change");
    this.gate = Objects.requireNonNull(gate, "gate");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.maxLateness = Objects.requireNonNull(maxLateness, "maxLateness");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("batchSize debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  /** Lo que pasó con una programación: se ejecutó, se omitió o se dejó para después. */
  private enum Outcome {
    EXECUTED,
    SKIPPED,
    DEFERRED
  }

  @Override
  @Transactional
  public Result execute() {
    Instant now = clock.instant();
    int executed = 0;
    int skipped = 0;
    int deferred = 0;
    for (ScheduledTransition schedule : schedules.claimDue(now, batchSize)) {
      switch (resolve(schedule, now)) {
        case EXECUTED -> executed++;
        case SKIPPED -> skipped++;
        case DEFERRED -> deferred++;
      }
    }
    change.done(USE_CASE, executed + skipped > 0 ? "processed" : "nothing");
    if (executed + skipped + deferred > 0) {
      LOG.info(
          "event=scheduled_transitions_run executed={} skipped={} deferred={} Transiciones"
              + " programadas procesadas",
          executed,
          skipped,
          deferred);
    }
    return new Result(executed, skipped, deferred);
  }

  private Outcome resolve(ScheduledTransition schedule, Instant now) {
    Optional<JobPosting> found = postings.findById(schedule.jobPostingId());
    if (found.isEmpty()) {
      return skip(schedule, SkipReason.POSTING_GONE, null, now);
    }
    JobPosting posting = found.get();
    if (!flags.isEnabledFor(FeatureFlags.SCHEDULED_TRANSITIONS, posting.recruiterAccountId())) {
      return Outcome.DEFERRED;
    }
    // BR-JOB-29: fuera de su día, ejecutar sería peor que no hacerlo.
    if (schedule.scheduledAt().plus(maxLateness).isBefore(now)) {
      return skip(schedule, SkipReason.EXPIRED, posting, now);
    }
    // BR-JOB-16: si el estado cambió desde que se programó, no se fuerza.
    if (posting.status() != schedule.from()) {
      return skip(schedule, SkipReason.STATE_CHANGED, posting, now);
    }
    if (!capabilities.isRecruiter(posting.recruiterAccountId())) {
      return skip(schedule, SkipReason.OWNER_NOT_RECRUITER, posting, now);
    }
    return move(schedule, posting, now);
  }

  private Outcome move(ScheduledTransition schedule, JobPosting posting, Instant now) {
    JobPosting moved;
    try {
      moved =
          posting.transition(
              schedule.to(),
              Initiator.SCHEDULED,
              JobRequirements.satisfiesPublication(change.requirementsOf(posting.id())),
              now);
      if (schedule.to() == JobStatus.PUBLISHED) {
        gate.requireAllowed(posting.recruiterAccountId());
      }
    } catch (PublishingDeniedException _) {
      return skip(schedule, SkipReason.PUBLISHING_DENIED, posting, now);
    } catch (ValidationFailedException _) {
      return skip(schedule, SkipReason.REQUIRED_TO_PUBLISH, posting, now);
    }
    // Si otra escritura se adelantó, queda pendiente: la pasada siguiente la ve con el estado real.
    if (!postings.updateIfVersion(moved, posting.version())) {
      return Outcome.DEFERRED;
    }
    change.publish(moved, JobPostingEvents.forTransition(posting.status(), moved.status()));
    schedules.markExecuted(schedule.id(), now);
    audit.append(
        new AuditEntry(
            posting.recruiterAccountId(),
            "JOB_POSTING_STATUS_CHANGED",
            "JOB_POSTING",
            posting.id().value(),
            Map.of(
                "from", posting.status().name(),
                "to", moved.status().name(),
                "scheduled", "true")));
    return Outcome.EXECUTED;
  }

  private Outcome skip(
      ScheduledTransition schedule, SkipReason reason, JobPosting posting, Instant now) {
    schedules.markSkipped(schedule.id(), reason, now);
    if (posting != null) {
      notices.notify(posting.recruiterAccountId(), SKIPPED_NOTICE);
    }
    return Outcome.SKIPPED;
  }
}
