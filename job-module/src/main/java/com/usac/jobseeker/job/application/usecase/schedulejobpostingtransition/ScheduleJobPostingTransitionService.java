package com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.domain.model.ScheduledTransitions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El candado por vacante pone
 * en fila dos programaciones simultáneas para que la validación de la cadena (BR-JOB-20) vea
 * siempre lo que dejó la anterior; reemplazar la pendiente del mismo destino (BR-JOB-15) y insertar
 * la nueva ocurren en la misma transacción, así nunca hay dos.
 */
public class ScheduleJobPostingTransitionService implements ScheduleJobPostingTransitionUseCase {

  private static final String USE_CASE = "schedule_job_posting_transition";

  private final JobChange change;
  private final ScheduledTransitionStorePort schedules;
  private final FeatureFlagsPort flags;
  private final AuditPort audit;
  private final Clock clock;
  private final Duration horizon;
  private final Supplier<UUID> ids;

  public ScheduleJobPostingTransitionService(
      JobChange change,
      ScheduledTransitionStorePort schedules,
      FeatureFlagsPort flags,
      AuditPort audit,
      Clock clock,
      Duration horizon,
      Supplier<UUID> ids) {
    this.change = Objects.requireNonNull(change, "change");
    this.schedules = Objects.requireNonNull(schedules, "schedules");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.horizon = Objects.requireNonNull(horizon, "horizon");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public ScheduledTransition execute(ScheduleJobPostingTransitionCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    // ADR-0033: mientras la función se valida, programar no existe para quien no la tiene.
    if (!flags.isEnabledFor(FeatureFlags.SCHEDULED_TRANSITIONS, command.owner())) {
      throw change.failed(USE_CASE, "disabled", new NotFoundException());
    }
    JobPosting posting = change.requireOwned(USE_CASE, command.owner(), command.id());
    schedules.lockSchedulesOf(posting.id());
    Instant now = clock.instant();
    ScheduledTransition candidate =
        ScheduledTransition.pending(
            ids.get(), posting.id(), command.from(), command.to(), command.scheduledAt(), now);
    ScheduledTransitions.Plan plan =
        change.guarded(
            USE_CASE,
            () ->
                ScheduledTransitions.plan(
                    candidate, schedules.findPending(posting.id()), now, horizon));
    // BR-JOB-15: la anterior hacia el mismo destino se cancela antes de insertar la nueva.
    schedules.cancelPendingTo(posting.id(), command.to(), now);
    schedules.insert(plan.toInsert());
    // REQ-P-04: quién programó qué, en la misma transacción.
    audit.append(
        new AuditEntry(
            command.owner(),
            "JOB_POSTING_TRANSITION_SCHEDULED",
            "JOB_POSTING",
            posting.id().value(),
            Map.of(
                "from", command.from().name(),
                "to", command.to().name(),
                "replaced", Integer.toString(plan.toCancel().size()))));
    change.done(USE_CASE, "scheduled");
    return plan.toInsert();
  }
}
