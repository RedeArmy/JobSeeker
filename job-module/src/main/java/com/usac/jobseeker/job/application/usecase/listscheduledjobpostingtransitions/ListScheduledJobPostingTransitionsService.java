package com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListScheduledJobPostingTransitionsService
    implements ListScheduledJobPostingTransitionsUseCase {

  private static final String USE_CASE = "list_scheduled_job_posting_transitions";

  /** Las más recientes que se muestran: la vista es del estado, no un historial completo. */
  static final int LIMIT = 20;

  private final JobChange change;
  private final ScheduledTransitionStorePort schedules;
  private final FeatureFlagsPort flags;

  public ListScheduledJobPostingTransitionsService(
      JobChange change, ScheduledTransitionStorePort schedules, FeatureFlagsPort flags) {
    this.change = Objects.requireNonNull(change, "change");
    this.schedules = Objects.requireNonNull(schedules, "schedules");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public List<ScheduledTransition> execute(AccountId owner, JobPostingId id) {
    change.requireRecruiter(USE_CASE, owner);
    if (!flags.isEnabledFor(FeatureFlags.SCHEDULED_TRANSITIONS, owner)) {
      throw change.failed(USE_CASE, "disabled", new NotFoundException());
    }
    return schedules.findRecent(change.requireOwned(USE_CASE, owner, id).id(), LIMIT);
  }
}
