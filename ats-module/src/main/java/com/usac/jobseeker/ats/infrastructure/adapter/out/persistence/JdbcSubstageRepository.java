package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.SubstageStorePort;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de los estados internos del reclutador (REQ-R-01, ADR-0032). El índice único por
 * `(vacante, columna, nombre sin mayúsculas)` decide los duplicados: de dos altas simultáneas con
 * el mismo nombre solo una escribe.
 */
public class JdbcSubstageRepository implements SubstageStorePort {

  private static final String ID = "id";
  private static final String JOB = "job";
  private static final String SELECT =
      "select id, job_posting_id, stage, name, position, created_at from pipeline_substages";

  private final JdbcClient jdbc;

  public JdbcSubstageRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<PipelineSubstage> findByJob(UUID jobPostingId) {
    return jdbc.sql(
            SELECT
                + " where job_posting_id = :job order by array_position(array['NEW','REVIEW',"
                + "'INTERVIEW','OFFER'], stage), position, lower(name)")
        .param(JOB, jobPostingId)
        .query((rows, n) -> substageOf(rows))
        .list();
  }

  @Override
  public Optional<PipelineSubstage> findById(UUID id) {
    return jdbc.sql(SELECT + " where id = :id")
        .param(ID, id)
        .query((rows, n) -> substageOf(rows))
        .optional();
  }

  @Override
  public boolean insert(PipelineSubstage substage) {
    return jdbc.sql(
                "insert into pipeline_substages (id, job_posting_id, stage, name, position,"
                    + " created_at) values (:id, :job, :stage, :name, :position, :createdAt)"
                    + " on conflict do nothing")
            .param(ID, substage.id())
            .param(JOB, substage.jobPostingId())
            .param("stage", substage.stage().name())
            .param("name", substage.name())
            .param("position", substage.position())
            .param("createdAt", Timestamp.from(substage.createdAt()))
            .update()
        == 1;
  }

  @Override
  public boolean rename(UUID id, String name) {
    return jdbc.sql(
                "update pipeline_substages set name = :name where id = :id and not exists ("
                    + "select 1 from pipeline_substages o where o.id <> :id"
                    + " and o.job_posting_id = pipeline_substages.job_posting_id"
                    + " and o.stage = pipeline_substages.stage and lower(o.name) = lower(:name))")
            .param(ID, id)
            .param("name", name)
            .update()
        == 1;
  }

  @Override
  public void setPositions(Map<UUID, Integer> positions) {
    UUID[] ids = positions.keySet().toArray(UUID[]::new);
    Integer[] order = new Integer[ids.length];
    for (int i = 0; i < ids.length; i++) {
      order[i] = positions.get(ids[i]);
    }
    jdbc.sql(
            "update pipeline_substages p set position = t.position from unnest(:ids::uuid[],"
                + " :positions::int[]) as t(id, position) where p.id = t.id")
        .param("ids", ids)
        .param("positions", order)
        .update();
  }

  @Override
  public void delete(UUID id) {
    jdbc.sql("delete from pipeline_substages where id = :id").param(ID, id).update();
  }

  @Override
  public void assign(UUID applicationId, UUID substageId, Instant now) {
    if (substageId == null) {
      jdbc.sql("delete from application_substages where application_id = :application")
          .param("application", applicationId)
          .update();
      return;
    }
    jdbc.sql(
            "insert into application_substages (application_id, substage_id, assigned_at)"
                + " values (:application, :substage, :now) on conflict (application_id) do update"
                + " set substage_id = excluded.substage_id, assigned_at = excluded.assigned_at")
        .param("application", applicationId)
        .param("substage", substageId)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public Optional<UUID> substageOf(UUID applicationId) {
    return jdbc.sql("select substage_id from application_substages where application_id = :id")
        .param(ID, applicationId)
        .query(UUID.class)
        .optional();
  }

  // Una consulta para todas (coding-standards §8.1).
  @Override
  public Map<UUID, UUID> substagesOf(Collection<UUID> applicationIds) {
    Map<UUID, UUID> found = new HashMap<>();
    if (applicationIds.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select application_id, substage_id from application_substages"
                + " where application_id = any(:ids)")
        .param("ids", applicationIds.toArray(UUID[]::new))
        .query(
            (rows, n) ->
                found.put(
                    rows.getObject("application_id", UUID.class),
                    rows.getObject("substage_id", UUID.class)))
        .list();
    return found;
  }

  private static PipelineSubstage substageOf(java.sql.ResultSet rows) throws java.sql.SQLException {
    return new PipelineSubstage(
        rows.getObject(ID, UUID.class),
        rows.getObject("job_posting_id", UUID.class),
        PipelineStage.valueOf(rows.getString("stage")),
        rows.getString("name"),
        rows.getInt("position"),
        rows.getTimestamp("created_at").toInstant());
  }
}
