package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.listcandidateapplications.CandidateApplication;
import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.MyApplicationAnswer;
import com.usac.jobseeker.ats.application.usecase.withdrawapplication.WithdrawApplicationCommand;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.tracker.application.support.CandidateApplicationsPort;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsQuery;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplication;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplicationsPage;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La pantalla solo traduce: etiquetas en español, nunca el motivo, y retirar llama a `ats`. */
class TrackerScreenControllerTest {

  private static final Instant AT = Instant.parse("2026-11-28T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID id = UUID.randomUUID();
  private final List<Object> withdrawn = new ArrayList<>();
  private String status = "ACTIVE";
  private String jobStatus = "PUBLISHED";

  private MyApplication mine() {
    return new MyApplication(
        id,
        UUID.randomUUID(),
        "Backend",
        jobStatus,
        status,
        "INTERVIEW",
        2,
        AT,
        AT,
        List.of(
            new CandidateApplicationsPort.Change(null, null, "ACTIVE", "NEW", "CANDIDATE", AT),
            new CandidateApplicationsPort.Change(
                "ACTIVE", "NEW", "ACTIVE", "INTERVIEW", "RECRUITER", AT)));
  }

  private boolean more;
  private final List<ListMyApplicationsQuery> asked = new ArrayList<>();

  private MyApplicationsPage pageOf(ListMyApplicationsQuery query, List<MyApplication> items) {
    asked.add(query);
    // Con `more` el total supera lo mostrado hasta esta página; sin él, lo iguala.
    long total = (long) (query.page() + 1) * query.size() + (more ? 1 : 0);
    return new MyApplicationsPage(items, query.page(), query.size(), total);
  }

  private final TrackerScreenController controller =
      new TrackerScreenController(
          query -> pageOf(query, List.of(mine())),
          query -> mine(),
          command -> {
            withdrawn.add(command);
            return new CandidateApplication(
                id, UUID.randomUUID(), "WITHDRAWN", "NEW", 3, AT, AT, List.of());
          },
          (candidate, application) ->
              List.of(
                  new MyApplicationAnswer(
                      0,
                      "SINGLE_CHOICE",
                      "¿Modalidad?",
                      "DESIRED_MODALITY",
                      List.of("REMOTE"),
                      "AUTO_FILLED_FROM_PROFILE"),
                  new MyApplicationAnswer(
                      1, "TEXT", "Portafolio", null, List.of(), "CANDIDATE_PROVIDED")));

  @Test
  void theListShowsTheColumnInSpanishAndMarksAPostingThatIsNoLongerPublished() {
    jobStatus = "DELETED";
    var model = new ExtendedModelMap();

    assertThat(controller.applications(principal, 0, model)).isEqualTo("tracker/applications");

    @SuppressWarnings("unchecked")
    var rows = (List<TrackerScreenController.Row>) model.get("applications");
    assertThat(rows)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.state()).isEqualTo("Entrevista");
              assertThat(r.jobMark()).isEqualTo("Eliminada");
              assertThat(r.active()).isTrue();
              assertThat(r.appliedOn()).isEqualTo("2026-11-28");
            });
  }

  // TD-080: el paginador ofrece «más antiguas» solo si las hay y «más recientes» desde la segunda.
  @Test
  void thePagerOffersOnlyTheDirectionsThatExist() {
    var first = new ExtendedModelMap();
    more = true;
    controller.applications(principal, 0, first);
    assertThat(first.get("previous")).isNull();
    assertThat(first.get("next")).isEqualTo(1);

    var middle = new ExtendedModelMap();
    controller.applications(principal, 3, middle);
    assertThat(middle.get("previous")).isEqualTo(2);
    assertThat(middle.get("next")).isEqualTo(4);

    var last = new ExtendedModelMap();
    more = false;
    controller.applications(principal, 4, last);
    assertThat(last.get("previous")).isEqualTo(3);
    assertThat(last.get("next")).isNull();
  }

  // Quien edita la dirección y pone una página torcida no ve un error: se le corrige.
  @Test
  void aTwistedPageNumberIsCorrectedInsteadOfShowingAnError() {
    controller.applications(principal, -5, new ExtendedModelMap());
    controller.applications(principal, Integer.MAX_VALUE, new ExtendedModelMap());

    assertThat(asked.get(0).page()).isZero();
    assertThat(asked.get(1).page()).isEqualTo(ListMyApplicationsQuery.MAX_PAGE);
  }

  @Test
  void theDetailCarriesTheHistoryWithWhoMovedIt() {
    var model = new ExtendedModelMap();

    assertThat(controller.application(principal, id.toString(), model))
        .isEqualTo("tracker/application");

    @SuppressWarnings("unchecked")
    var history = (List<TrackerScreenController.Step>) model.get("history");
    assertThat(history)
        .extracting(TrackerScreenController.Step::state, TrackerScreenController.Step::by)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Recibida", "Tú"),
            org.assertj.core.groups.Tuple.tuple("Entrevista", "El reclutador"));
    // BR-APPQ-09: sus respuestas al postular, con su origen y los catálogos en español.
    @SuppressWarnings("unchecked")
    var answers = (List<TrackerScreenController.Answered>) model.get("answers");
    assertThat(answers)
        .containsExactly(
            new TrackerScreenController.Answered("¿Modalidad?", "Remoto", "Tomada de tu perfil"),
            new TrackerScreenController.Answered("Portafolio", "Sin respuesta", "Escrita por ti"));
  }

  @Test
  void withdrawingCallsAtsAndAnswersWithTheContentAndANotice() {
    var model = new ExtendedModelMap();

    assertThat(controller.withdraw(principal, id.toString(), model))
        .isEqualTo("tracker/application :: content");
    assertThat(((WithdrawApplicationCommand) withdrawn.get(0)).candidate().value())
        .isEqualTo(caller);
    assertThat((String) model.get("notice")).contains("Retiraste");
  }

  // BR-TRACK-03: cada final se lee en español y un descarte es «No continúa».
  @Test
  void everyEndingHasItsSpanishLabel() {
    assertThat(ApplicationLabels.publicState("REJECTED", "OFFER")).isEqualTo("No continúa");
    assertThat(ApplicationLabels.publicState("HIRED", "OFFER")).isEqualTo("Contratado");
    assertThat(ApplicationLabels.publicState("WITHDRAWN", "NEW")).isEqualTo("Retirada");
    assertThat(ApplicationLabels.publicState("ACTIVE", "REVIEW")).isEqualTo("En revisión");
    assertThat(ApplicationLabels.jobMark("PUBLISHED")).isNull();
    assertThat(ApplicationLabels.jobMark(null)).isEqualTo("No disponible");
    assertThat(ApplicationLabels.day(null)).isEmpty();
  }

  @Test
  void errorsAnswerWithTheirViewsAndAnIdThatIsNotAUuidDoesNotExist() {
    var model = new ExtendedModelMap();

    assertThat(controller.cannotWithdraw(model)).isEqualTo("tracker/application :: errors");
    assertThat(controller.notFound()).isEqualTo("tracker/not-found");
    assertThat(controller.forbidden()).isEqualTo("tracker/forbidden");
    var empty = new ExtendedModelMap();
    assertThatThrownBy(() -> controller.application(principal, "x", empty))
        .isInstanceOf(NotFoundException.class);
  }
}
