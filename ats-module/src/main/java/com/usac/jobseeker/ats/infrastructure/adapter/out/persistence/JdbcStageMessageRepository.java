package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.StageMessageStorePort;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de los mensajes por columna (REQ-R-06, ADR-0032). */
public class JdbcStageMessageRepository implements StageMessageStorePort {

  private static final String JOB = "job";
  private static final String STAGE = "stage";

  private final JdbcClient jdbc;

  public JdbcStageMessageRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Map<PipelineStage, String> findByJob(UUID jobPostingId) {
    Map<PipelineStage, String> found = new EnumMap<>(PipelineStage.class);
    jdbc.sql("select stage, body from stage_messages where job_posting_id = :job")
        .param(JOB, jobPostingId)
        .query(
            (rows, n) ->
                found.put(PipelineStage.valueOf(rows.getString(STAGE)), rows.getString("body")))
        .list();
    return found;
  }

  @Override
  public Optional<String> find(UUID jobPostingId, PipelineStage stage) {
    return jdbc.sql(
            "select body from stage_messages where job_posting_id = :job and stage = :stage")
        .param(JOB, jobPostingId)
        .param(STAGE, stage.name())
        .query(String.class)
        .optional();
  }

  @Override
  public void upsert(UUID jobPostingId, PipelineStage stage, String body, Instant now) {
    jdbc.sql(
            "insert into stage_messages (job_posting_id, stage, body, updated_at) values (:job,"
                + " :stage, :body, :now) on conflict (job_posting_id, stage) do update set body ="
                + " excluded.body, updated_at = excluded.updated_at")
        .param(JOB, jobPostingId)
        .param(STAGE, stage.name())
        .param("body", body)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public void delete(UUID jobPostingId, PipelineStage stage) {
    jdbc.sql("delete from stage_messages where job_posting_id = :job and stage = :stage")
        .param(JOB, jobPostingId)
        .param(STAGE, stage.name())
        .update();
  }
}
