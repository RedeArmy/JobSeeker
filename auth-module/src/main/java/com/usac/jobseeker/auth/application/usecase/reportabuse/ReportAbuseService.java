package com.usac.jobseeker.auth.application.usecase.reportabuse;

import com.usac.jobseeker.auth.application.support.AbuseReportStorePort;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Cualquier cuenta puede
 * denunciar. Repetir una denuncia abierta sobre lo mismo no falla ni suma: devuelve la misma
 * respuesta, así el botón no revela si ya había una. La métrica y el log no llevan identificadores
 * de personas (BR-DATA-01).
 */
public class ReportAbuseService implements ReportAbuseUseCase {

  private static final String USE_CASE = "report_abuse";

  private final AbuseReportStorePort reports;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public ReportAbuseService(
      AbuseReportStorePort reports, UseCaseMetricsPort metrics, Supplier<UUID> ids, Clock clock) {
    this.reports = Objects.requireNonNull(reports, "reports");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public Result execute(ReportAbuseCommand command) {
    AbuseReport report =
        AbuseReport.open(
            ids.get(),
            command.reporter(),
            command.kind(),
            command.targetId(),
            command.reason(),
            command.note(),
            clock.instant());
    boolean created = reports.insertIfNoneOpen(report);
    metrics.count(USE_CASE, created ? "created" : "duplicate");
    return new Result(report.id(), created);
  }
}
