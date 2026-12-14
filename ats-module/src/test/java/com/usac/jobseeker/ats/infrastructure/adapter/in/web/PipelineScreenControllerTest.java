package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.getapplication.ApplicationDetail;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelineItem;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelinePage;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationCommand;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La pantalla del pipeline solo traduce: tablero por columnas, etiquetas y mensajes en español. */
class PipelineScreenControllerTest {

  private static final FeatureFlagsPort NO_FLAGS =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return false;
        }
      };

  private static final Instant AT = Instant.parse("2026-11-28T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final UUID application = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private boolean truncated;

  private final ApplicantScoresPort.Score scored =
      new ApplicantScoresPort.Score(
          "OK",
          72.6,
          false,
          "v1",
          70.0,
          new ApplicantScoresPort.Breakdown(
              0.8,
              0.3,
              0.7,
              0.75,
              List.of(
                  new ApplicantScoresPort.Dimension("SKILLS", "AVAILABLE", 0.9, 0.35, "Java"),
                  new ApplicantScoresPort.Dimension("SALARY", "NOT_DECLARED", 0, 0, "Sin dato"))));
  private final ApplicantProfilesPort.Profile ana =
      new ApplicantProfilesPort.Profile("Ana", "Backend", "ana@example.test", null, false);

  // Los estados internos del reclutador: uno de la columna de la postulación abierta y otro ajeno.
  private final List<UUID> created = new java.util.ArrayList<>();
  private final com.usac.jobseeker.ats.domain.model.PipelineSubstage pending =
      new com.usac.jobseeker.ats.domain.model.PipelineSubstage(
          UUID.randomUUID(),
          UUID.randomUUID(),
          com.usac.jobseeker.ats.domain.model.PipelineStage.INTERVIEW,
          "Prueba técnica",
          0,
          AT);
  private final com.usac.jobseeker.ats.domain.model.PipelineSubstage elsewhere =
      new com.usac.jobseeker.ats.domain.model.PipelineSubstage(
          UUID.randomUUID(),
          UUID.randomUUID(),
          com.usac.jobseeker.ats.domain.model.PipelineStage.OFFER,
          "Oferta enviada",
          0,
          AT);

  private com.usac.jobseeker.ats.application.usecase.listsubstages.SubstageBoard labels() {
    var assignments = new java.util.HashMap<UUID, UUID>();
    assignments.put(application, pending.id());
    if (!created.isEmpty()) {
      assignments.put(created.get(0), pending.id());
    }
    return new com.usac.jobseeker.ats.application.usecase.listsubstages.SubstageBoard(
        List.of(pending, elsewhere), assignments);
  }

  private PipelineItem item(String status, String stage, String reason) {
    UUID id = UUID.randomUUID();
    created.add(id);
    return new PipelineItem(
        id, ana, status, stage, reason, 1, AT, AT, ApplicantScoresPort.Score.notCalculatedYet());
  }

  private final PipelineScreenController controller =
      new PipelineScreenController(
          query -> {
            received.add(query);
            return new PipelinePage(
                List.of(
                    item("ACTIVE", "NEW", null),
                    item("ACTIVE", "OFFER", null),
                    item("REJECTED", "REVIEW", "NOT_A_FIT")),
                0,
                100,
                truncated ? 500 : 3,
                truncated);
          },
          query ->
              new ApplicationDetail(
                  application,
                  job,
                  ana,
                  "ACTIVE",
                  "INTERVIEW",
                  null,
                  2,
                  AT,
                  AT,
                  scored,
                  List.of(
                      new ApplicationDetail.Change(
                          null, null, "ACTIVE", "NEW", "CANDIDATE", null, AT),
                      new ApplicationDetail.Change(
                          "ACTIVE", "NEW", "REJECTED", "NEW", "RECRUITER", "OTHER", AT))),
          command -> moved(command),
          command -> moved(command),
          command -> moved(command),
          query -> URI.create("https://almacen.example/firmada"),
          new PipelineBoardExtras(query -> labels(), NO_FLAGS));

  private MovedApplication moved(Object command) {
    received.add(command);
    return new MovedApplication(application, "ACTIVE", "OFFER", null, 3, AT);
  }

  @Test
  void theBoardGroupsActiveApplicationsByPublicColumnAndKeepsTheFinishedApart() {
    var model = new ExtendedModelMap();

    assertThat(controller.board(principal, job.toString(), null, model)).isEqualTo("ats/pipeline");

    @SuppressWarnings("unchecked")
    var columns = (List<PipelineScreenController.Column>) model.get("columns");
    assertThat(columns)
        .extracting(PipelineScreenController.Column::title)
        .containsExactly("Recibida", "En revisión", "Entrevista", "Oferta");
    assertThat(columns).extracting(c -> c.cards().size()).containsExactly(1, 0, 0, 1);
    @SuppressWarnings("unchecked")
    var finished = (List<PipelineScreenController.Card>) model.get("finished");
    assertThat(finished)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.state()).isEqualTo("Descartado");
              assertThat(c.reason()).isEqualTo("No encaja con el puesto");
              assertThat(c.score()).isEqualTo("Puntaje pendiente");
            });
    assertThat(model).containsEntry("partial", false);
  }

  @Test
  void aBoardWithMoreApplicationsThanFitSaysSo() {
    truncated = true;
    var model = new ExtendedModelMap();

    controller.board(principal, job.toString(), null, model);

    assertThat(model).containsEntry("partial", true);
  }

  @Test
  void theDetailShowsTheScoreBreakdownHistoryAndTheOtherColumns() {
    var model = new ExtendedModelMap();

    assertThat(controller.application(principal, application.toString(), model))
        .isEqualTo("ats/application");

    assertThat(model).containsEntry("score", "73 % · preliminar");
    @SuppressWarnings("unchecked")
    var dimensions = (List<PipelineScreenController.Dimension>) model.get("dimensions");
    assertThat(dimensions)
        .extracting(
            PipelineScreenController.Dimension::name, PipelineScreenController.Dimension::score)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Habilidades", "90 %"),
            org.assertj.core.groups.Tuple.tuple("Salario", "—"));
    @SuppressWarnings("unchecked")
    var history = (List<PipelineScreenController.Step>) model.get("history");
    assertThat(history)
        .extracting(PipelineScreenController.Step::reason)
        .containsExactly(null, "Otro motivo");
    @SuppressWarnings("unchecked")
    var others = (List<java.util.Map.Entry<String, String>>) model.get("otherStages");
    assertThat(others)
        .extracting(java.util.Map.Entry::getKey)
        .doesNotContain("INTERVIEW")
        .hasSize(3);
  }

  @Test
  void eachMoveCallsItsUseCaseAndAnswersWithANotice() {
    var model = new ExtendedModelMap();
    String id = application.toString();

    controller.changeStage(principal, id, "OFFER", 2L, null, model);
    assertThat((String) model.get("notice")).isEqualTo("Movida a «Oferta».");
    controller.decide(principal, id, "REJECTED", "NOT_A_FIT", 3L, model);
    assertThat((String) model.get("notice")).contains("No continúa");
    controller.decide(principal, id, "HIRED", " ", 4L, model);
    assertThat((String) model.get("notice")).contains("contratado");
    controller.reopen(principal, id, 5L, model);
    assertThat((String) model.get("notice")).contains("Reabierta");

    assertThat(((ChangeApplicationStageCommand) received.get(0)).stage())
        .isEqualTo(PipelineStage.OFFER);
    assertThat(((DecideApplicationCommand) received.get(1)).reason())
        .isEqualTo(RejectionReason.NOT_A_FIT);
    assertThat(((DecideApplicationCommand) received.get(2)).reason()).isNull();
    assertThat(((ReopenApplicationCommand) received.get(3)).expectedVersion()).isEqualTo(5);
  }

  @Test
  void theCvIsARedirectAndAMissingVersionOrBadValueIsRejected() {
    assertThat(controller.cv(principal, application.toString()).getStatusCode().value())
        .isEqualTo(302);
    var model = new ExtendedModelMap();
    String id = application.toString();

    assertThatThrownBy(() -> controller.changeStage(principal, id, "OFFER", null, null, model))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> controller.changeStage(principal, id, "LATER", 1L, null, model))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> controller.board(principal, "x", null, model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void everyErrorHasItsSpanishMessageOrView() {
    var model = new ExtendedModelMap();

    assertThat(controller.stale(model)).isEqualTo("ats/application :: errors");
    assertThat(controller.invalidTransition(model)).isEqualTo("ats/application :: errors");
    assertThat(controller.invalidState(model)).isEqualTo("ats/application :: errors");
    controller.invalid(
        new ValidationFailedException(List.of(new FieldViolation("reason", "REQUIRED"))), model);
    @SuppressWarnings("unchecked")
    var errors = (List<String>) model.get("errors");
    assertThat(errors).containsExactly("Elige un motivo para descartar; el candidato no lo verá.");
    controller.invalid(
        new ValidationFailedException(List.of(new FieldViolation("version", "REQUIRED"))), model);
    assertThat(controller.notFound()).isEqualTo("ats/not-found");
    assertThat(controller.gone()).isEqualTo("ats/cv-gone");
    assertThat(controller.forbidden()).isEqualTo("ats/forbidden");
  }

  @Test
  void aCalibratedScoreHasNoPreliminaryMarkAndAPendingOneHasNoNumber() {
    assertThat(
            PipelineLabels.score(new ApplicantScoresPort.Score("OK", 80.2, true, "v1", null, null)))
        .isEqualTo("80 %");
    assertThat(PipelineLabels.score(null)).isEqualTo("Puntaje pendiente");
    assertThat(PipelineLabels.reason(null)).isNull();
    assertThat(PipelineLabels.reason("NUEVO")).isEqualTo("NUEVO");
    assertThat(PipelineLabels.day(null)).isEmpty();
  }

  // REQ-R-01: la etiqueta aparece en la tarjeta y en el detalle, y el detalle ofrece los estados de
  // su columna y no los de otra.
  @Test
  void theBoardAndTheDetailShowTheInternalStateOnlyToTheRecruiter() {
    var board = new ExtendedModelMap();
    controller.board(principal, job.toString(), null, board);
    var detail = new ExtendedModelMap();
    controller.application(principal, application.toString(), detail);

    @SuppressWarnings("unchecked")
    var columns = (List<PipelineScreenController.Column>) board.get("columns");
    assertThat(columns.get(0).cards())
        .singleElement()
        .extracting("substage")
        .isEqualTo("Prueba técnica");
    assertThat(columns.get(3).cards()).singleElement().extracting("substage").isNull();
    assertThat(board).containsEntry("jobId", job);
    assertThat(detail).containsEntry("currentSubstage", "Prueba técnica");
    @SuppressWarnings("unchecked")
    var options = (List<java.util.Map.Entry<String, String>>) detail.get("stageSubstages");
    assertThat(options)
        .singleElement()
        .extracting(java.util.Map.Entry::getValue)
        .isEqualTo("Prueba técnica");
  }

  @Test
  void onlyTheTwoKnownErrorCodesBecomeAMessageAndNothingElseIsReflected() {
    var duplicate = new ExtendedModelMap();
    var invalid = new ExtendedModelMap();
    var hostile = new ExtendedModelMap();

    controller.board(principal, job.toString(), "duplicate", duplicate);
    controller.board(principal, job.toString(), "invalid", invalid);
    controller.board(principal, job.toString(), "<script>alert(1)</script>", hostile);

    assertThat((String) duplicate.get("substageError")).startsWith("Ya existe");
    assertThat((String) invalid.get("substageError")).startsWith("El nombre debe");
    assertThat(hostile.get("substageError")).isNull();
  }

  @Test
  void movingFromTheScreenCarriesTheChosenInternalState() {
    var model = new ExtendedModelMap();
    UUID chosen = UUID.randomUUID();

    controller.changeStage(
        principal, application.toString(), "INTERVIEW", 2L, chosen.toString(), model);
    controller.changeStage(principal, application.toString(), "OFFER", 3L, " ", model);

    assertThat(received)
        .filteredOn(ChangeApplicationStageCommand.class::isInstance)
        .extracting(c -> ((ChangeApplicationStageCommand) c).substageId())
        .containsExactly(chosen, null);
  }
}
