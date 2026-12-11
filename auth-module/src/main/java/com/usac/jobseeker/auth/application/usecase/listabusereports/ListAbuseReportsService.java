package com.usac.jobseeker.auth.application.usecase.listabusereports;

import com.usac.jobseeker.auth.application.support.AbuseReportStorePort;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Para quien no es operador
 * la cola no existe (`404`). Verla queda auditado (REQ-P-04): trae datos de quien denunció.
 */
public class ListAbuseReportsService implements ListAbuseReportsUseCase {

  private static final String USE_CASE = "list_abuse_reports";

  private final OperatorPolicyPort operators;
  private final AbuseReportStorePort reports;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;

  public ListAbuseReportsService(
      OperatorPolicyPort operators,
      AbuseReportStorePort reports,
      AuditPort audit,
      UseCaseMetricsPort metrics) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.reports = Objects.requireNonNull(reports, "reports");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public AbuseReportPage execute(ListAbuseReportsQuery query) {
    if (!operators.isOperator(query.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    if (query.page() < 0 || query.page() > ListAbuseReportsQuery.MAX_PAGE) {
      throw new ValidationFailedException(List.of(new FieldViolation("page", "OUT_OF_RANGE")));
    }
    if (query.size() < 1 || query.size() > ListAbuseReportsQuery.MAX_SIZE) {
      throw new ValidationFailedException(List.of(new FieldViolation("size", "OUT_OF_RANGE")));
    }
    // Se pide una de más para saber si hay otra página sin contar toda la tabla.
    List<AbuseReport> found =
        reports.findByStatus(query.status(), (long) query.page() * query.size(), query.size() + 1);
    boolean hasNext = found.size() > query.size();
    audit.append(
        new AuditEntry(
            query.operator(),
            "ABUSE_REPORTS_VIEWED",
            "ABUSE_REPORT",
            query.operator().value(),
            Map.of("status", query.status().name())));
    metrics.count(USE_CASE, "ok");
    return new AbuseReportPage(hasNext ? found.subList(0, query.size()) : found, hasNext);
  }
}
