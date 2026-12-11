package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.AbuseReportStorePort;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de las denuncias (REQ-P-05, ADR-0032). El índice único parcial decide quién gana
 * una denuncia repetida; el cierre es condicional por estado, así de dos operadores solo uno
 * cierra.
 */
public class JdbcAbuseReportRepository implements AbuseReportStorePort {

  private static final String ID = "id";
  private static final String SELECT =
      "select id, reporter_account_id, target_kind, target_id, reason, note, status, created_at"
          + " from abuse_reports";

  private final JdbcClient jdbc;

  public JdbcAbuseReportRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean insertIfNoneOpen(AbuseReport report) {
    return jdbc.sql(
                "insert into abuse_reports (id, reporter_account_id, target_kind, target_id,"
                    + " reason, note, status, created_at) values (:id, :reporter, :kind, :target,"
                    + " :reason, :note, 'OPEN', :createdAt) on conflict do nothing")
            .param(ID, report.id())
            .param("reporter", report.reporter().value())
            .param("kind", report.targetKind().name())
            .param("target", report.targetId())
            .param("reason", report.reason().name())
            .param("note", report.note())
            .param("createdAt", Timestamp.from(report.createdAt()))
            .update()
        == 1;
  }

  @Override
  public Optional<AbuseReport> findById(UUID id) {
    return jdbc.sql(SELECT + " where id = :id")
        .param(ID, id)
        .query((rows, n) -> reportOf(rows))
        .optional();
  }

  @Override
  public List<AbuseReport> findByStatus(ReportStatus status, long offset, int limit) {
    return jdbc.sql(
            SELECT + " where status = :status order by created_at, id limit :limit offset :offset")
        .param("status", status.name())
        .param("limit", limit)
        .param("offset", offset)
        .query((rows, n) -> reportOf(rows))
        .list();
  }

  @Override
  public boolean resolveIfOpen(
      UUID id, ReportStatus decision, AccountId operator, String note, Instant now) {
    return jdbc.sql(
                "update abuse_reports set status = :decision, resolved_by_account_id = :operator,"
                    + " resolution_note = :note, resolved_at = :now where id = :id"
                    + " and status = 'OPEN'")
            .param(ID, id)
            .param("decision", decision.name())
            .param("operator", operator.value())
            .param("note", note)
            .param("now", Timestamp.from(now))
            .update()
        == 1;
  }

  private static AbuseReport reportOf(java.sql.ResultSet rows) throws java.sql.SQLException {
    return new AbuseReport(
        rows.getObject(ID, UUID.class),
        new AccountId(rows.getObject("reporter_account_id", UUID.class)),
        ReportTarget.valueOf(rows.getString("target_kind")),
        rows.getObject("target_id", UUID.class),
        ReportReason.valueOf(rows.getString("reason")),
        rows.getString("note"),
        ReportStatus.valueOf(rows.getString("status")),
        rows.getTimestamp("created_at").toInstant());
  }
}
