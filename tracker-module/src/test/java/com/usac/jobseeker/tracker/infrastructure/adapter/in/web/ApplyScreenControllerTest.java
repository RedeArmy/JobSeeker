package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedApplication;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Postular desde la pantalla: llama a `ats` con la clave y traduce cada rechazo a un mensaje. */
class ApplyScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final UUID application = UUID.randomUUID();
  private final List<SubmitApplicationCommand> sent = new ArrayList<>();

  private final ApplyScreenController controller =
      new ApplyScreenController(
          command -> {
            sent.add(command);
            return new SubmittedApplication(
                application, command.jobPostingId(), "ACTIVE", "NEW", 1, Instant.EPOCH);
          });

  @SuppressWarnings("unchecked")
  private static List<String> errors(ExtendedModelMap model) {
    return (List<String>) model.get("errors");
  }

  @SuppressWarnings("unchecked")
  private static List<ApplyScreenController.Link> links(ExtendedModelMap model) {
    return (List<ApplyScreenController.Link>) model.get("links");
  }

  @Test
  void applyingSendsTheCallerTheJobAndTheKeyAndAnswersWithTheApplication() {
    var model = new ExtendedModelMap();

    assertThat(controller.apply(principal, job.toString(), "clave-1", model))
        .isEqualTo("tracker/apply :: done");

    assertThat(model.get("applicationId")).isEqualTo(application);
    assertThat(sent)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.candidate().value()).isEqualTo(caller);
              assertThat(c.jobPostingId()).isEqualTo(job);
              assertThat(c.idempotencyKey()).isEqualTo("clave-1");
            });
  }

  @Test
  void aBlankKeyIsNoKeyAndAJobThatIsNotAUuidDoesNotExist() {
    controller.apply(principal, job.toString(), " ", new ExtendedModelMap());
    var model = new ExtendedModelMap();

    assertThat(sent.get(0).idempotencyKey()).isNull();
    assertThatThrownBy(() -> controller.apply(principal, "x", null, model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void whatIsMissingIsListedWithWhereToCompleteIt() {
    var model = new ExtendedModelMap();

    assertThat(
            controller.missing(
                new ApplicationRequirementsMissingException(List.of("CV", "CONTACT", "OTRO")),
                model))
        .isEqualTo("tracker/apply :: errors");

    assertThat(errors(model)).containsExactly("Antes de postular te falta:");
    assertThat(links(model))
        .extracting(ApplyScreenController.Link::href)
        .containsExactly("/app/candidate-cv", "/app/candidate-profile", "/app/home");
  }

  @Test
  void everyRejectionHasItsSpanishMessage() {
    var already = new ExtendedModelMap();
    controller.denied(
        new ApplicationDeniedException(ApplicationDeniedException.Reason.ALREADY_APPLIED), already);
    var own = new ExtendedModelMap();
    controller.denied(
        new ApplicationDeniedException(ApplicationDeniedException.Reason.SELF_APPLICATION), own);
    var model = new ExtendedModelMap();

    assertThat(errors(already)).containsExactly("Ya postulaste a esta vacante.");
    assertThat(links(already))
        .extracting(ApplyScreenController.Link::href)
        .containsExactly("/app/applications");
    assertThat(errors(own)).containsExactly("No puedes postular a una vacante tuya.");
    controller.notAccepting(model);
    assertThat(errors(model)).containsExactly("Esta vacante dejó de recibir postulaciones.");
    controller.gone(model);
    assertThat(errors(model)).containsExactly("Esta vacante ya no está disponible.");
    controller.notCandidate(model);
    assertThat(errors(model)).first().asString().contains("capacidad de candidato");
    assertThat(controller.reload(model)).isEqualTo("tracker/apply :: errors");
    assertThat(errors(model)).first().asString().contains("Recarga");
  }
}
