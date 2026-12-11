package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.listabusereports.AbuseReportPage;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsQuery;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseCommand;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportCommand;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Denunciar y moderar por la API y por las pantallas: la cuenta sale del token. */
class AbuseReportControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId who = new AccountId(caller);
  private final UUID target = UUID.randomUUID();
  private final UUID reportId = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private final AbuseReport sample =
      new AbuseReport(
          reportId,
          who,
          ReportTarget.PROFILE,
          target,
          ReportReason.FALSE_DATA,
          "nota",
          ReportStatus.OPEN,
          Instant.parse("2026-12-10T10:00:00Z"));

  private final ReportAbuseUseCase report =
      command -> {
        received.add(command);
        return new ReportAbuseUseCase.Result(reportId, true);
      };

  private final AbuseReportController api =
      new AbuseReportController(
          report,
          query -> {
            received.add(query);
            return new AbuseReportPage(List.of(sample), true);
          },
          command -> received.add(command));
  private final AbuseReportScreenController screen =
      new AbuseReportScreenController(
          report,
          query -> {
            received.add(query);
            return new AbuseReportPage(List.of(sample), false);
          },
          command -> received.add(command));

  @Test
  void theApiReportsWithTheCallerFromTheTokenAndTranslatesTheCatalogs() {
    var received1 =
        api.report(
            principal, new AbuseReportController.Request(" job_posting ", target, "fraud", "n"));

    assertThat(received1.id()).isEqualTo(reportId);
    assertThat(received)
        .containsExactly(
            new ReportAbuseCommand(who, ReportTarget.JOB_POSTING, target, ReportReason.FRAUD, "n"));
    for (var bad :
        List.of(
            new AbuseReportController.Request(null, target, "FRAUD", null),
            new AbuseReportController.Request("OTRO", target, "FRAUD", null),
            new AbuseReportController.Request("PROFILE", null, "FRAUD", null),
            new AbuseReportController.Request("PROFILE", target, "raro", null))) {
      assertThatThrownBy(() -> api.report(principal, bad))
          .isInstanceOf(ValidationFailedException.class);
    }
  }

  @Test
  void theApiQueueAndResolutionSendTheOperatorAndRejectABadDecision() {
    var page = api.reports(principal, "open", 0, 20);
    api.resolve(
        principal, reportId.toString(), new AbuseReportController.Resolution("actioned", "x"));

    assertThat(page.content())
        .singleElement()
        .extracting(AbuseReportController.Item::kind)
        .isEqualTo("PROFILE");
    assertThat(page.hasNext()).isTrue();
    assertThat(received)
        .containsExactly(
            new ListAbuseReportsQuery(who, ReportStatus.OPEN, 0, 20),
            new ResolveAbuseReportCommand(who, reportId, ReportStatus.ACTIONED, "x"));
    assertThat(api.reports(principal, null, 0, 20).content()).hasSize(1);
    assertThatThrownBy(
            () ->
                api.resolve(
                    principal,
                    reportId.toString(),
                    new AbuseReportController.Resolution(null, null)))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                api.resolve(
                    principal, "no-uuid", new AbuseReportController.Resolution("DISMISSED", null)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aBlankStatusMeansTheOpenQueueAndABlankKindOrReasonIsRequired() {
    api.reports(principal, "  ", 0, 20);
    assertThat(received).containsExactly(new ListAbuseReportsQuery(who, ReportStatus.OPEN, 0, 20));
    assertThatThrownBy(() -> api.reports(principal, "raro", 0, 20))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                api.report(
                    principal, new AbuseReportController.Request("PROFILE", target, " ", null)))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                api.report(
                    principal, new AbuseReportController.Request(" ", target, "FRAUD", null)))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void theScreenFormNamesWhatIsReportedAndNeverReflectsTheInput() {
    var model = new ExtendedModelMap();

    assertThat(screen.form("PROFILE", target.toString(), model)).isEqualTo("auth/report");
    assertThat(model)
        .containsEntry("kind", "PROFILE")
        .containsEntry("kindLabel", "este perfil")
        .containsEntry("target", target);

    var hostile = new ExtendedModelMap();
    screen.form("<script>", "<script>", hostile);
    assertThat(hostile.get("kind")).isNull();
    assertThat(hostile.get("target")).isNull();
  }

  @Test
  void theScreenSendsAReportAndShowsTheThanksOrTheErrorInTheSameForm() {
    var model = new ExtendedModelMap();

    assertThat(screen.send(principal, "JOB_POSTING", target.toString(), "FRAUD", "n", model))
        .isEqualTo("auth/report-received");
    assertThat(received).singleElement().isInstanceOf(ReportAbuseCommand.class);

    var refused = new ExtendedModelMap();
    assertThat(screen.send(principal, "JOB_POSTING", target.toString(), "inventado", null, refused))
        .isEqualTo("auth/report");
    assertThat((String) refused.get("error")).contains("500");
  }

  @Test
  void theScreenFormAsksForWhatIsMissingAndRejectsAnIncompleteReport() {
    var empty = new ExtendedModelMap();
    screen.form(null, null, empty);
    assertThat(empty.get("kind")).isNull();
    assertThat(empty).containsEntry("kindLabel", "esta vacante");

    var model = new ExtendedModelMap();
    for (String[] bad :
        new String[][] {
          {null, target.toString(), "FRAUD"},
          {"PROFILE", null, "FRAUD"},
          {"PROFILE", target.toString(), null},
          {"PROFILE", "no-uuid", "FRAUD"},
        }) {
      assertThat(screen.send(principal, bad[0], bad[1], bad[2], null, model))
          .isEqualTo("auth/report");
    }
    assertThat(received).isEmpty();
  }

  @Test
  void theOperatorScreenListsAndDecidesThenGoesBackToTheQueue() {
    var model = new ExtendedModelMap();

    assertThat(screen.queue(principal, "ACTIONED", model)).isEqualTo("auth/operator-reports");
    assertThat(model).containsEntry("status", "ACTIONED").containsEntry("hasNext", false);
    @SuppressWarnings("unchecked")
    var rows = (List<AbuseReportScreenController.Row>) model.get("reports");
    assertThat(rows)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.kind()).isEqualTo("Perfil");
              assertThat(r.reason()).isEqualTo("Datos falsos");
              assertThat(r.on()).isEqualTo("2026-12-10");
            });
    screen.queue(principal, "raro", new ExtendedModelMap());

    assertThat(screen.decide(principal, reportId.toString(), "DISMISSED", "n"))
        .isEqualTo("redirect:/app/operator/reports");
    assertThatThrownBy(() -> screen.decide(principal, "x", "DISMISSED", null))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("auth/metrics-not-found");
    assertThat(received)
        .contains(
            new ResolveAbuseReportCommand(who, reportId, ReportStatus.DISMISSED, "n"),
            new ListAbuseReportsQuery(who, ReportStatus.OPEN, 0, 50));
  }

  @Test
  void aMissingTargetOrReasonIsRequiredAndAnOpenQueueRowsReadInSpanish() {
    assertThatThrownBy(
            () ->
                api.report(
                    principal, new AbuseReportController.Request("PROFILE", null, "FRAUD", null)))
        .isInstanceOf(ValidationFailedException.class);
    var jobPosting =
        new AbuseReport(
            reportId,
            who,
            ReportTarget.JOB_POSTING,
            target,
            ReportReason.FRAUD,
            null,
            ReportStatus.OPEN,
            Instant.parse("2026-12-10T10:00:00Z"));
    var queue =
        new AbuseReportScreenController(
            report, query -> new AbuseReportPage(List.of(jobPosting), false), command -> {});
    var model = new ExtendedModelMap();

    queue.queue(principal, null, model);

    @SuppressWarnings("unchecked")
    var rows = (List<AbuseReportScreenController.Row>) model.get("reports");
    assertThat(rows)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.kind()).isEqualTo("Vacante");
              assertThat(r.note()).isNull();
            });
    assertThat(model).containsEntry("status", "OPEN");
  }

  // Un estado en blanco es la cola abierta; una decisión en blanco es un dato que falta.
  @Test
  void aBlankDecisionIsRequiredAndABlankQueueStatusMeansOpen() {
    assertThatThrownBy(
            () ->
                api.resolve(
                    principal,
                    reportId.toString(),
                    new AbuseReportController.Resolution(" ", null)))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(api.reports(principal, "", 0, 20).content()).hasSize(1);
  }
}
