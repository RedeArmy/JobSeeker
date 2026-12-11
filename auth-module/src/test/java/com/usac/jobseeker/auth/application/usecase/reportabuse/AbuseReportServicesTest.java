package com.usac.jobseeker.auth.application.usecase.reportabuse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.AbuseReportStorePort;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsQuery;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsService;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportCommand;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportService;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** REQ-P-05: denunciar, ver la cola y resolver, con la regla de operadores y la bandeja. */
class AbuseReportServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

  private final AccountId reporter = new AccountId(UUID.randomUUID());
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final UUID target = UUID.randomUUID();
  private final Map<UUID, AbuseReport> rows = new LinkedHashMap<>();
  private final Map<UUID, ReportStatus> decided = new LinkedHashMap<>();
  private final List<String> metrics = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private boolean raceLost;

  private final AbuseReportStorePort store =
      new AbuseReportStorePort() {
        @Override
        public boolean insertIfNoneOpen(AbuseReport r) {
          boolean open =
              rows.values().stream()
                  .anyMatch(
                      o ->
                          o.reporter().equals(r.reporter())
                              && o.targetKind() == r.targetKind()
                              && o.targetId().equals(r.targetId())
                              && decided.getOrDefault(o.id(), ReportStatus.OPEN)
                                  == ReportStatus.OPEN);
          if (!open) {
            rows.put(r.id(), r);
          }
          return !open;
        }

        @Override
        public Optional<AbuseReport> findById(UUID id) {
          return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<AbuseReport> findByStatus(ReportStatus status, long offset, int limit) {
          return rows.values().stream()
              .filter(r -> decided.getOrDefault(r.id(), ReportStatus.OPEN) == status)
              .skip(offset)
              .limit(limit)
              .toList();
        }

        @Override
        public boolean resolveIfOpen(
            UUID id, ReportStatus decision, AccountId by, String note, Instant now) {
          if (raceLost || decided.containsKey(id)) {
            return false;
          }
          decided.put(id, decision);
          return true;
        }
      };

  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final ReportAbuseService report =
      new ReportAbuseService(store, (u, o) -> metrics.add(o), UUID::randomUUID, clock);
  private final ListAbuseReportsService list =
      new ListAbuseReportsService(
          account -> account.equals(operator), store, audit::add, (u, o) -> metrics.add(o));
  private final ResolveAbuseReportService resolve =
      new ResolveAbuseReportService(
          account -> account.equals(operator),
          store,
          events::add,
          audit::add,
          (u, o) -> metrics.add(o),
          UUID::randomUUID,
          clock);

  private ReportAbuseUseCase.Result send() {
    return report.execute(
        new ReportAbuseCommand(
            reporter,
            ReportTarget.JOB_POSTING,
            target,
            ReportReason.FRAUD,
            " Cobra por postular "));
  }

  @Test
  void aReportIsStoredCleanAndARepeatedOpenOneDoesNotAddAnother() {
    var first = send();
    var second = send();

    assertThat(first.created()).isTrue();
    assertThat(second.created()).isFalse();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(first.id()).note()).isEqualTo("Cobra por postular");
    assertThat(metrics).containsExactly("created", "duplicate");
  }

  // Los saltos de línea y tabuladores son parte de escribir una nota; los demás controles no.
  @Test
  void lineBreaksAndTabsAreAllowedInANote() {
    var result =
        report.execute(
            new ReportAbuseCommand(
                reporter, ReportTarget.PROFILE, target, ReportReason.OTHER, "uno\ndos\r\n\ttres"));

    assertThat(rows.get(result.id()).note()).contains("dos");
  }

  @Test
  void anInvalidNoteIsRejectedAndNothingIsStored() {
    for (String bad : new String[] {"x".repeat(501), "a\u0000b"}) {
      var reportAbuse =
          new ReportAbuseCommand(reporter, ReportTarget.PROFILE, target, ReportReason.OTHER, bad);
      assertThatThrownBy(() -> report.execute(reportAbuse))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(rows).isEmpty();
    assertThat(
            report
                .execute(
                    new ReportAbuseCommand(
                        reporter, ReportTarget.PROFILE, target, ReportReason.OTHER, "   "))
                .created())
        .isTrue();
    assertThat(rows.values()).singleElement().extracting(AbuseReport::note).isNull();
  }

  @Test
  void onlyAnOperatorSeesTheQueueAndViewingItIsAudited() {
    send();

    assertThat(list.execute(new ListAbuseReportsQuery(operator, null, 0, 10)).reports()).hasSize(1);
    assertThat(audit)
        .singleElement()
        .satisfies(a -> assertThat(a.action()).isEqualTo("ABUSE_REPORTS_VIEWED"));
    var listAbuseReports = new ListAbuseReportsQuery(reporter, null, 0, 10);
    assertThatThrownBy(() -> list.execute(listAbuseReports)).isInstanceOf(NotFoundException.class);
    var listAbuseReports2 = new ListAbuseReportsQuery(operator, null, -1, 10);
    assertThatThrownBy(() -> list.execute(listAbuseReports2))
        .isInstanceOf(ValidationFailedException.class);
    var listAbuseReports3 = new ListAbuseReportsQuery(operator, null, 0, 101);
    assertThatThrownBy(() -> list.execute(listAbuseReports3))
        .isInstanceOf(ValidationFailedException.class);
    var listAbuseReports4 = new ListAbuseReportsQuery(operator, null, 0, 0);
    assertThatThrownBy(() -> list.execute(listAbuseReports4))
        .isInstanceOf(ValidationFailedException.class);
    var listAbuseReports5 =
        new ListAbuseReportsQuery(operator, null, ListAbuseReportsQuery.MAX_PAGE + 1, 10);
    assertThatThrownBy(() -> list.execute(listAbuseReports5))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(metrics).contains("not_operator");
  }

  @Test
  void theQueueSaysWhetherThereIsAnotherPageWithoutCountingEverything() {
    for (int i = 0; i < 3; i++) {
      report.execute(
          new ReportAbuseCommand(
              reporter, ReportTarget.JOB_POSTING, UUID.randomUUID(), ReportReason.OTHER, null));
    }

    var page = list.execute(new ListAbuseReportsQuery(operator, ReportStatus.OPEN, 0, 2));

    assertThat(page.reports()).hasSize(2);
    assertThat(page.hasNext()).isTrue();
    assertThat(list.execute(new ListAbuseReportsQuery(operator, ReportStatus.OPEN, 1, 2)).hasNext())
        .isFalse();
  }

  @Test
  void actioningPublishesTheTargetWithoutWhoReportedAndDismissingPublishesNothing() {
    UUID kept = send().id();
    UUID other =
        report
            .execute(
                new ReportAbuseCommand(
                    reporter,
                    ReportTarget.PROFILE,
                    UUID.randomUUID(),
                    ReportReason.OFFENSIVE,
                    null))
            .id();

    resolve.execute(
        new ResolveAbuseReportCommand(operator, kept, ReportStatus.ACTIONED, "confirmado"));
    resolve.execute(new ResolveAbuseReportCommand(operator, other, ReportStatus.DISMISSED, null));

    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("moderation.report_actioned");
              assertThat(e.payload())
                  .contains("JOB_POSTING", target.toString())
                  .doesNotContain(reporter.toString());
            });
    assertThat(audit)
        .extracting(AuditEntry::action)
        .containsExactly("ABUSE_REPORT_ACTIONED", "ABUSE_REPORT_DISMISSED");
    assertThat(audit.get(0).details()).containsExactly(Map.entry("target", "JOB_POSTING"));
  }

  @Test
  void aStrangerAnUnknownReportOrAnOpenDecisionAreRefusedAndASecondDecisionLoses() {
    UUID id = send().id();

    var resolveAbuseReport =
        new ResolveAbuseReportCommand(reporter, id, ReportStatus.ACTIONED, null);
    assertThatThrownBy(() -> resolve.execute(resolveAbuseReport))
        .isInstanceOf(NotFoundException.class);
    var resolveAbuseReport2 =
        new ResolveAbuseReportCommand(operator, UUID.randomUUID(), ReportStatus.ACTIONED, null);
    assertThatThrownBy(() -> resolve.execute(resolveAbuseReport2))
        .isInstanceOf(NotFoundException.class);
    var resolveAbuseReport3 = new ResolveAbuseReportCommand(operator, id, ReportStatus.OPEN, null);
    assertThatThrownBy(() -> resolve.execute(resolveAbuseReport3))
        .isInstanceOf(ValidationFailedException.class);
    var resolveAbuseReport4 =
        new ResolveAbuseReportCommand(operator, id, ReportStatus.ACTIONED, "x".repeat(501));
    assertThatThrownBy(() -> resolve.execute(resolveAbuseReport4))
        .isInstanceOf(ValidationFailedException.class);
    resolve.execute(new ResolveAbuseReportCommand(operator, id, ReportStatus.DISMISSED, null));
    var resolveAbuseReport5 =
        new ResolveAbuseReportCommand(operator, id, ReportStatus.ACTIONED, null);
    assertThatThrownBy(() -> resolve.execute(resolveAbuseReport5))
        .isInstanceOf(InvalidStateException.class);
    assertThat(events).isEmpty();
    assertThat(metrics)
        .contains("not_operator", "not_found", "invalid", "dismissed", "already_resolved");
  }
}
