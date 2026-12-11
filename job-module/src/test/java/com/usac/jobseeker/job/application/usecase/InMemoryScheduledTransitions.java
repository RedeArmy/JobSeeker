package com.usac.jobseeker.job.application.usecase;

import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduleState;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Doble en memoria de las programaciones, con las mismas condiciones de la tabla real. */
public final class InMemoryScheduledTransitions implements ScheduledTransitionStorePort {

  public final Map<UUID, ScheduledTransition> rows = new LinkedHashMap<>();

  /** Las veces que se tomó el candado de una vacante. */
  public final List<JobPostingId> locked = new ArrayList<>();

  @Override
  public void lockSchedulesOf(JobPostingId posting) {
    locked.add(posting);
  }

  @Override
  public List<ScheduledTransition> findPending(JobPostingId posting) {
    return rows.values().stream()
        .filter(s -> s.jobPostingId().equals(posting) && s.isPending())
        .sorted(Comparator.comparing(ScheduledTransition::scheduledAt))
        .toList();
  }

  @Override
  public List<ScheduledTransition> findRecent(JobPostingId posting, int limit) {
    return rows.values().stream()
        .filter(s -> s.jobPostingId().equals(posting))
        .sorted(Comparator.comparing(ScheduledTransition::scheduledAt).reversed())
        .limit(limit)
        .toList();
  }

  @Override
  public void insert(ScheduledTransition schedule) {
    rows.put(schedule.id(), schedule);
  }

  @Override
  public boolean cancel(UUID id, JobPostingId posting, Instant now) {
    ScheduledTransition s = rows.get(id);
    if (s == null || !s.jobPostingId().equals(posting) || !s.isPending()) {
      return false;
    }
    resolve(s, ScheduleState.CANCELLED, null, now);
    return true;
  }

  @Override
  public int cancelPendingTo(JobPostingId posting, JobStatus to, Instant now) {
    List<ScheduledTransition> pending =
        findPending(posting).stream().filter(s -> s.to() == to).toList();
    pending.forEach(s -> resolve(s, ScheduleState.CANCELLED, null, now));
    return pending.size();
  }

  @Override
  public List<ScheduledTransition> claimDue(Instant now, int limit) {
    return rows.values().stream()
        .filter(s -> s.isPending() && !s.scheduledAt().isAfter(now))
        .sorted(Comparator.comparing(ScheduledTransition::scheduledAt))
        .limit(limit)
        .toList();
  }

  @Override
  public void markExecuted(UUID id, Instant now) {
    resolve(rows.get(id), ScheduleState.EXECUTED, null, now);
  }

  @Override
  public void markSkipped(UUID id, ScheduledTransition.SkipReason reason, Instant now) {
    resolve(rows.get(id), ScheduleState.SKIPPED, reason, now);
  }

  public ScheduledTransition get(UUID id) {
    return rows.get(id);
  }

  private void resolve(
      ScheduledTransition s,
      ScheduleState state,
      ScheduledTransition.SkipReason reason,
      Instant at) {
    rows.put(
        s.id(),
        new ScheduledTransition(
            s.id(),
            s.jobPostingId(),
            s.from(),
            s.to(),
            s.scheduledAt(),
            state,
            reason,
            s.createdAt(),
            at));
  }
}
