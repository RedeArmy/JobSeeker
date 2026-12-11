package com.usac.jobseeker.auth.application.usecase.resolveabusereport;

import com.usac.jobseeker.auth.application.support.AbuseReportStorePort;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Un operador descarta una
 * denuncia o actúa sobre ella. Actuar publica `moderation.report_actioned` con el tipo y el
 * identificador del objetivo, sin quién denunció: `job` cierra la vacante y el resto reacciona por
 * su cuenta (el módulo dueño del objetivo decide cómo retirarlo). Cierre y evento van en la misma
 * transacción (ADR-0016). Solo se cierra una abierta, y el cierre es condicional: de dos operadores
 * simultáneos gana uno.
 */
public class ResolveAbuseReportService implements ResolveAbuseReportUseCase {

  private static final String USE_CASE = "resolve_abuse_report";
  public static final String EVENT_TYPE = "moderation.report_actioned";
  private static final String AGGREGATE = "ABUSE_REPORT";

  private final OperatorPolicyPort operators;
  private final AbuseReportStorePort reports;
  private final DomainEventPublisherPort events;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public ResolveAbuseReportService(
      OperatorPolicyPort operators,
      AbuseReportStorePort reports,
      DomainEventPublisherPort events,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.reports = Objects.requireNonNull(reports, "reports");
    this.events = Objects.requireNonNull(events, "events");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(ResolveAbuseReportCommand command) {
    if (!operators.isOperator(command.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    if (command.decision() == ReportStatus.OPEN) {
      metrics.count(USE_CASE, "invalid");
      throw new ValidationFailedException(List.of(new FieldViolation("decision", "INVALID_VALUE")));
    }
    String note = AbuseReport.cleanNote("note", command.note());
    AbuseReport report =
        reports
            .findById(command.reportId())
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    if (!reports.resolveIfOpen(
        report.id(), command.decision(), command.operator(), note, clock.instant())) {
      metrics.count(USE_CASE, "already_resolved");
      throw new InvalidStateException();
    }
    if (command.decision() == ReportStatus.ACTIONED) {
      events.publish(actioned(report));
    }
    // REQ-P-04: quién decidió qué sobre qué, sin el texto de la denuncia.
    audit.append(
        new AuditEntry(
            command.operator(),
            "ABUSE_REPORT_" + command.decision().name(),
            AGGREGATE,
            report.id(),
            Map.of("target", report.targetKind().name())));
    metrics.count(USE_CASE, command.decision().name().toLowerCase(java.util.Locale.ROOT));
  }

  // Sin quien denunció ni el texto: el consumidor solo necesita saber qué retirar.
  private OutboxEvent actioned(AbuseReport report) {
    return new OutboxEvent(
        ids.get(),
        AGGREGATE,
        report.id(),
        1,
        EVENT_TYPE,
        OutboxEvent.FIRST_EVENT_VERSION,
        "{\"targetKind\":\""
            + report.targetKind().name()
            + "\",\"targetId\":\""
            + report.targetId()
            + "\"}",
        MDC.get("traceId"));
  }
}
