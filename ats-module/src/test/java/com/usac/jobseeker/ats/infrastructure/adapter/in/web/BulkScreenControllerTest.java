package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelineItem;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelinePage;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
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

/** TD-088: la pantalla de las acciones en lote, con su confirmación y el resultado de cada una. */
class BulkScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId who = new AccountId(caller);
  private final UUID job = UUID.randomUUID();
  private final UUID first = UUID.randomUUID();
  private final UUID second = UUID.randomUUID();
  private final List<BulkChangeApplicationsCommand> received = new ArrayList<>();
  private boolean enabled = true;
  private BulkChangeApplicationsUseCase.Result secondResult =
      BulkChangeApplicationsUseCase.Result.OK;

  private PipelineItem item(UUID id, String name, String stage) {
    return new PipelineItem(
        id,
        new ApplicantProfilesPort.Profile(name, null, null, null, false),
        "ACTIVE",
        stage,
        null,
        3,
        Instant.EPOCH,
        Instant.EPOCH,
        ApplicantScoresPort.Score.notCalculatedYet());
  }

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return enabled;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return enabled;
        }
      };

  private final BulkScreenController screen =
      new BulkScreenController(
          query ->
              new PipelinePage(
                  List.of(item(first, "Ana", "NEW"), item(second, "Beto", "REVIEW")),
                  0,
                  100,
                  2,
                  false),
          command -> {
            received.add(command);
            return List.of(
                new BulkChangeApplicationsUseCase.Outcome(
                    first, BulkChangeApplicationsUseCase.Result.OK),
                new BulkChangeApplicationsUseCase.Outcome(second, secondResult));
          },
          flags);

  @Test
  void theSectionListsTheActiveApplicationsWithTheirVersionAndPaintsNothingWhenOff() {
    var on = new ExtendedModelMap();
    assertThat(screen.section(principal, job.toString(), on)).isEqualTo("ats/bulk :: section");
    @SuppressWarnings("unchecked")
    var candidates = (List<BulkScreenController.Candidate>) on.get("candidates");
    assertThat(candidates)
        .extracting(BulkScreenController.Candidate::value)
        .containsExactly(first + ":3", second + ":3");
    assertThat(candidates)
        .extracting(BulkScreenController.Candidate::name)
        .containsExactly("Ana", "Beto");
    assertThat(on).containsEntry("enabled", true);

    enabled = false;
    var off = new ExtendedModelMap();
    screen.section(principal, job.toString(), off);
    assertThat(off).containsEntry("enabled", false);
    assertThat(off.get("candidates")).isNull();
  }

  @Test
  void thePreviewSaysWhatWillHappenToHowManyAndKeepsTheChoiceForTheConfirmation() {
    var move = new ExtendedModelMap();
    assertThat(
            screen.preview(
                principal,
                job.toString(),
                List.of(first + ":3", second + ":3"),
                "move",
                "offer",
                null,
                move))
        .isEqualTo("ats/bulk :: confirm");
    assertThat(move)
        .containsEntry("count", 2)
        .containsEntry("action", "MOVE")
        .containsEntry("stage", "OFFER");
    assertThat((String) move.get("what")).isEqualTo("mover a «Oferta»");

    var reject = new ExtendedModelMap();
    screen.preview(
        principal,
        job.toString(),
        List.of(first + ":3"),
        "REJECT",
        null,
        "position_filled",
        reject);
    assertThat((String) reject.get("what"))
        .startsWith("descartar con el motivo")
        .contains("el candidato no lo verá");
    assertThat(received).isEmpty();
  }

  @Test
  void anIncompleteChoiceComesBackToTheFormWithAnError() {
    for (var bad :
        List.of(
            new Object[] {List.<String>of(), "MOVE", "NEW", null},
            new Object[] {null, "MOVE", "NEW", null},
            new Object[] {List.of(first + ":3"), "MOVE", null, null},
            new Object[] {List.of(first + ":3"), "REJECT", null, "raro"},
            new Object[] {List.of(first + ":3"), "DELETE", null, null},
            new Object[] {List.of(first + ":3"), null, null, null})) {
      var model = new ExtendedModelMap();
      @SuppressWarnings("unchecked")
      var items = (List<String>) bad[0];

      assertThat(
              screen.preview(
                  principal,
                  job.toString(),
                  items,
                  (String) bad[1],
                  (String) bad[2],
                  (String) bad[3],
                  model))
          .isEqualTo("ats/bulk :: section");
      assertThat((String) model.get("error")).contains("Elige entre 1 y 50");
    }
    var tooMany = new ArrayList<String>();
    for (int i = 0; i < 51; i++) {
      tooMany.add(UUID.randomUUID() + ":1");
    }
    var model = new ExtendedModelMap();
    screen.preview(principal, job.toString(), tooMany, "MOVE", "NEW", null, model);
    assertThat((String) model.get("error")).contains("Elige entre 1 y 50");
  }

  @Test
  void applyingSendsOneCommandAndShowsTheOutcomeOfEachApplicationInWords() {
    secondResult = BulkChangeApplicationsUseCase.Result.STALE_STATE;
    var model = new ExtendedModelMap();

    assertThat(
            screen.apply(
                principal,
                job.toString(),
                List.of(first + ":3", second + ":3"),
                "MOVE",
                "INTERVIEW",
                null,
                model))
        .isEqualTo("ats/bulk :: result");

    assertThat(received)
        .containsExactly(
            new BulkChangeApplicationsCommand(
                who,
                job,
                new BulkChangeApplicationsCommand.Action.Move(PipelineStage.INTERVIEW),
                List.of(
                    new BulkChangeApplicationsCommand.Item(first, 3),
                    new BulkChangeApplicationsCommand.Item(second, 3))));
    @SuppressWarnings("unchecked")
    var lines = (List<BulkScreenController.Line>) model.get("lines");
    assertThat(lines).extracting(BulkScreenController.Line::name).containsExactly("Ana", "Beto");
    assertThat(lines)
        .extracting(BulkScreenController.Line::outcome)
        .containsExactly("Hecho", "Cambió mientras decidías: revísala");
    assertThat(model).containsEntry("done", 1L).containsEntry("total", 2);
  }

  @Test
  void rejectingCarriesTheReasonAndAnUnknownApplicationIsNamedGenerically() {
    var model = new ExtendedModelMap();
    var other = UUID.randomUUID();
    var stranger =
        new BulkScreenController(
            query -> new PipelinePage(List.of(), 0, 100, 0, false),
            command -> {
              received.add(command);
              return List.of(
                  new BulkChangeApplicationsUseCase.Outcome(
                      other, BulkChangeApplicationsUseCase.Result.NOT_FOUND));
            },
            flags);

    stranger.apply(
        principal, job.toString(), List.of(other + ":1"), "reject", null, "other", model);

    assertThat(received.get(0).action())
        .isEqualTo(new BulkChangeApplicationsCommand.Action.Reject(RejectionReason.OTHER));
    @SuppressWarnings("unchecked")
    var lines = (List<BulkScreenController.Line>) model.get("lines");
    assertThat(lines)
        .singleElement()
        .satisfies(
            l -> {
              assertThat(l.name()).isEqualTo("Candidato");
              assertThat(l.outcome()).isEqualTo("No se encontró");
              assertThat(l.ok()).isFalse();
            });
  }

  @Test
  void aTwistedItemAnIncompleteActionOrAnOffFlagAreRefusedWithoutReachingTheUseCase() {
    var model = new ExtendedModelMap();

    assertThatThrownBy(
            () ->
                screen.apply(
                    principal,
                    job.toString(),
                    List.of("no-es-un-item"),
                    "MOVE",
                    "NEW",
                    null,
                    model))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                screen.apply(
                    principal, job.toString(), List.of(first + ":x"), "MOVE", "NEW", null, model))
        .isInstanceOf(ValidationFailedException.class);
    // Un identificador torcido antes de los dos puntos, o ninguno, también se rechaza.
    for (String twisted : List.of("no-uuid:3", ":3")) {
      assertThatThrownBy(
              () ->
                  screen.apply(
                      principal, job.toString(), List.of(twisted), "MOVE", "NEW", null, model))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThatThrownBy(
            () ->
                screen.apply(
                    principal, job.toString(), List.of(first + ":3"), "MOVE", null, null, model))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> screen.section(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
    enabled = false;
    assertThatThrownBy(
            () ->
                screen.preview(
                    principal, job.toString(), List.of(first + ":3"), "MOVE", "NEW", null, model))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () ->
                screen.apply(
                    principal, job.toString(), List.of(first + ":3"), "MOVE", "NEW", null, model))
        .isInstanceOf(NotFoundException.class);
    assertThat(received).isEmpty();
  }
}
