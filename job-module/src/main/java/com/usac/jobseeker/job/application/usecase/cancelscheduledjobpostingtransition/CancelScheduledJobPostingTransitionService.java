package com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La cancelación es
 * condicional a que siga pendiente: una que el proceso ya ejecutó u omitió no se puede cancelar, y
 * se responde igual que una que no existe.
 */
public class CancelScheduledJobPostingTransitionService
    implements CancelScheduledJobPostingTransitionUseCase {

  private static final String USE_CASE = "cancel_scheduled_job_posting_transition";

  private final JobChange change;
  private final ScheduledTransitionStorePort schedules;
  private final FeatureFlagsPort flags;
  private final AuditPort audit;
  private final Clock clock;

  public CancelScheduledJobPostingTransitionService(
      JobChange change,
      ScheduledTransitionStorePort schedules,
      FeatureFlagsPort flags,
      AuditPort audit,
      Clock clock) {
    this.change = Objects.requireNonNull(change, "change");
    this.schedules = Objects.requireNonNull(schedules, "schedules");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(Command command) {
    change.requireRecruiter(USE_CASE, command.owner());
    if (!flags.isEnabledFor(FeatureFlags.SCHEDULED_TRANSITIONS, command.owner())) {
      throw change.failed(USE_CASE, "disabled", new NotFoundException());
    }
    JobPosting posting = change.requireOwned(USE_CASE, command.owner(), command.id());
    if (!schedules.cancel(command.scheduleId(), posting.id(), clock.instant())) {
      throw change.failed(USE_CASE, "not_found", new NotFoundException());
    }
    audit.append(
        new AuditEntry(
            command.owner(),
            "JOB_POSTING_TRANSITION_CANCELLED",
            "JOB_POSTING",
            posting.id().value(),
            Map.of("schedule", command.scheduleId().toString())));
    change.done(USE_CASE, "cancelled");
  }
}
