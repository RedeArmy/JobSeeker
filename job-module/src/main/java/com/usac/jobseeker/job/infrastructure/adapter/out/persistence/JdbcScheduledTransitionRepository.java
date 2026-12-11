package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduleState;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de las transiciones programadas (ADR-0032). Cada resolución es condicional al
 * estado `PENDING`, así una programación que otra escritura ya resolvió no se resuelve dos veces; y
 * el barrido toma las filas con `FOR UPDATE SKIP LOCKED` para que dos instancias no repitan una.
 */
public class JdbcScheduledTransitionRepository implements ScheduledTransitionStorePort {

  private static final String ID = "id";
  private static final String POSTING = "posting";
  private static final String NOW = "now";
  private static final String COLUMNS =
      "id, job_posting_id, from_status, to_status, scheduled_at, state, skip_reason, created_at,"
          + " resolved_at";
  private static final String SELECT =
      "select " + COLUMNS + " from job_posting_scheduled_transitions";

  private final JdbcClient jdbc;

  public JdbcScheduledTransitionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void lockSchedulesOf(JobPostingId posting) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "job_posting_schedules:" + posting.value())
        .query()
        .singleValue();
  }

  @Override
  public List<ScheduledTransition> findPending(JobPostingId posting) {
    return jdbc.sql(
            SELECT
                + " where job_posting_id = :posting and state = 'PENDING' order by scheduled_at, id")
        .param(POSTING, posting.value())
        .query((rows, n) -> scheduleOf(rows))
        .list();
  }

  @Override
  public List<ScheduledTransition> findRecent(JobPostingId posting, int limit) {
    return jdbc.sql(
            SELECT + " where job_posting_id = :posting order by scheduled_at desc, id limit :limit")
        .param(POSTING, posting.value())
        .param("limit", limit)
        .query((rows, n) -> scheduleOf(rows))
        .list();
  }

  @Override
  public void insert(ScheduledTransition schedule) {
    jdbc.sql(
            "insert into job_posting_scheduled_transitions (id, job_posting_id, from_status,"
                + " to_status, scheduled_at, state, created_at) values (:id, :posting, :from, :to,"
                + " :at, 'PENDING', :created)")
        .param(ID, schedule.id())
        .param(POSTING, schedule.jobPostingId().value())
        .param("from", schedule.from().name())
        .param("to", schedule.to().name())
        .param("at", Timestamp.from(schedule.scheduledAt()))
        .param("created", Timestamp.from(schedule.createdAt()))
        .update();
  }

  @Override
  public boolean cancel(UUID id, JobPostingId posting, Instant now) {
    return jdbc.sql(
                "update job_posting_scheduled_transitions set state = 'CANCELLED', resolved_at ="
                    + " :now where id = :id and job_posting_id = :posting and state = 'PENDING'")
            .param(ID, id)
            .param(POSTING, posting.value())
            .param(NOW, Timestamp.from(now))
            .update()
        == 1;
  }

  @Override
  public int cancelPendingTo(JobPostingId posting, JobStatus to, Instant now) {
    return jdbc.sql(
            "update job_posting_scheduled_transitions set state = 'CANCELLED', resolved_at = :now"
                + " where job_posting_id = :posting and to_status = :to and state = 'PENDING'")
        .param(POSTING, posting.value())
        .param("to", to.name())
        .param(NOW, Timestamp.from(now))
        .update();
  }

  @Override
  public List<ScheduledTransition> claimDue(Instant now, int limit) {
    return jdbc.sql(
            SELECT
                + " where state = 'PENDING' and scheduled_at <= :now order by scheduled_at, id"
                + " limit :limit for update skip locked")
        .param(NOW, Timestamp.from(now))
        .param("limit", limit)
        .query((rows, n) -> scheduleOf(rows))
        .list();
  }

  @Override
  public void markExecuted(UUID id, Instant now) {
    jdbc.sql(
            "update job_posting_scheduled_transitions set state = 'EXECUTED', resolved_at = :now"
                + " where id = :id and state = 'PENDING'")
        .param(ID, id)
        .param(NOW, Timestamp.from(now))
        .update();
  }

  @Override
  public void markSkipped(UUID id, ScheduledTransition.SkipReason reason, Instant now) {
    jdbc.sql(
            "update job_posting_scheduled_transitions set state = 'SKIPPED', skip_reason = :reason,"
                + " resolved_at = :now where id = :id and state = 'PENDING'")
        .param(ID, id)
        .param("reason", reason.name())
        .param(NOW, Timestamp.from(now))
        .update();
  }

  private static ScheduledTransition scheduleOf(ResultSet rows) throws SQLException {
    String reason = rows.getString("skip_reason");
    OffsetDateTime resolved = rows.getObject("resolved_at", OffsetDateTime.class);
    return new ScheduledTransition(
        rows.getObject(ID, UUID.class),
        new JobPostingId(rows.getObject("job_posting_id", UUID.class)),
        JobStatus.valueOf(rows.getString("from_status")),
        JobStatus.valueOf(rows.getString("to_status")),
        rows.getObject("scheduled_at", OffsetDateTime.class).toInstant(),
        ScheduleState.valueOf(rows.getString("state")),
        reason == null ? null : ScheduledTransition.SkipReason.valueOf(reason),
        rows.getObject("created_at", OffsetDateTime.class).toInstant(),
        resolved == null ? null : resolved.toInstant());
  }
}
