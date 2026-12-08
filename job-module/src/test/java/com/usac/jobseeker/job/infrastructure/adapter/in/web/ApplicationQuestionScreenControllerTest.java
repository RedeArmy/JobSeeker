package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las preguntas de postulación en la pantalla de gestión (TDD de job §10.9, sub-paso 1). */
class ApplicationQuestionScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final String id = UUID.randomUUID().toString();
  private final List<ManageApplicationQuestionsCommand> changes = new ArrayList<>();
  private boolean configurable = true;
  private List<ApplicationQuestion> stored =
      ApplicationQuestions.of(
          List.of(
              new ApplicationQuestionDraft(
                  QuestionType.TEXT, "¿Por qué te interesa?", true, null, null, null, null),
              new ApplicationQuestionDraft(
                  null, "¿Has usado Java?", false, null, ProfileField.SKILL, "Java", null)));

  private JobPosting posting() {
    return JobPosting.create(
        new JobPostingId(UUID.fromString(id)),
        new AccountId(caller),
        JobDetails.of("Backend", "Java", null, null, null, null, null, null),
        Instant.parse("2026-12-08T10:00:00Z"));
  }

  private ApplicationQuestionsView view() {
    return new ApplicationQuestionsView(posting(), stored, configurable);
  }

  private final ManagePage page =
      new ManagePage(
          query -> new JobPostingView(posting(), List.of(), true),
          query -> new EligibilityRulesView(posting(), List.of()),
          query -> List.of(),
          query -> view());

  private final ApplicationQuestionScreenController controller =
      new ApplicationQuestionScreenController(
          query -> view(),
          command -> {
            changes.add(command);
            stored = ApplicationQuestions.of(command.questions());
            return view();
          },
          page);

  private static ApplicationQuestionScreenController.QuestionForm free(
      QuestionType type, String prompt, String options, long version) {
    return new ApplicationQuestionScreenController.QuestionForm(
        type, prompt, true, options, null, null, version);
  }

  @Test
  void addingAFreeChoiceQuestionSplitsTheOptionsByLine() {
    var model = new ExtendedModelMap();

    String view =
        controller.add(
            principal,
            id,
            free(QuestionType.SINGLE_CHOICE, "¿Cuándo\r\nempiezas?", "Ya\r\n\r\n En un mes \n", 1),
            model);

    assertThat(view).isEqualTo(ManagePage.CONTENT_FRAGMENT);
    ApplicationQuestionDraft added = changes.getFirst().questions().get(2);
    assertThat(added.prompt()).isEqualTo("¿Cuándo\nempiezas?");
    assertThat(added.options()).containsExactly("Ya", "En un mes");
    // Lo guardado se reenvía igual: añadir no toca las demás.
    assertThat(changes.getFirst().questions().get(1).field()).isEqualTo(ProfileField.SKILL);
    assertThat(changes.getFirst().questions().get(1).fieldParameter()).isEqualTo("Java");
    assertThat(model.get("notice")).isEqualTo("Pregunta añadida.");
    @SuppressWarnings("unchecked")
    var lines = (List<ManagePage.QuestionLine>) model.get("questions");
    assertThat(lines.get(1).prefilledFrom()).isEqualTo("la habilidad Java");
    assertThat(lines.get(2).type()).isEqualTo("Una opción");
  }

  @Test
  void aLinkedQuestionIsAddedWithItsFieldAndWithoutAType() {
    var form =
        new ApplicationQuestionScreenController.QuestionForm(
            null, "¿Cuántos años?", null, "", ProfileField.YEARS_OF_EXPERIENCE, " ", 1L);

    controller.add(principal, id, form, new ExtendedModelMap());

    ApplicationQuestionDraft added = changes.getFirst().questions().get(2);
    assertThat(added.field()).isEqualTo(ProfileField.YEARS_OF_EXPERIENCE);
    assertThat(added.type()).isNull();
    assertThat(added.fieldParameter()).isNull();
    assertThat(added.options()).isNull();
  }

  @Test
  void removingAndMovingUpRebuildTheWholeSet() {
    controller.moveUp(principal, id, 1, 1L, new ExtendedModelMap());
    assertThat(stored)
        .extracting(ApplicationQuestion::prompt)
        .containsExactly("¿Has usado Java?", "¿Por qué te interesa?");

    controller.remove(principal, id, 0, 1L, new ExtendedModelMap());
    assertThat(stored)
        .extracting(ApplicationQuestion::prompt)
        .containsExactly("¿Por qué te interesa?");

    // Subir la primera no cambia el orden, pero se envía igual: el caso de uso ve que no cambió.
    controller.moveUp(principal, id, 0, 1L, new ExtendedModelMap());
    assertThat(stored).hasSize(1);
  }

  @Test
  void aVersionOrAPositionThatNoLongerMatchesIsStale() {
    var form = free(QuestionType.TEXT, "¿Algo más?", null, 7);
    var model = new ExtendedModelMap();

    assertThatThrownBy(() -> controller.add(principal, id, form, model))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> controller.remove(principal, id, 5, 1L, model))
        .isInstanceOf(StaleStateException.class);
    assertThat(changes).isEmpty();
    assertThat(controller.stale(model)).isEqualTo("job/manage :: errors");
  }

  @Test
  void theFlagOffShowsTheQuestionsAsReadOnly() {
    configurable = false;
    var model = new ExtendedModelMap();

    page.fill(principal, model, new JobPostingView(posting(), List.of(), true));

    assertThat(model.get("questionsConfigurable")).isEqualTo(false);
    assertThat((List<?>) model.get("questions")).hasSize(2);
    assertThat(model.get("questionsFull")).isEqualTo(false);
  }

  @Test
  void rejectionsAreSaidInWordsOfTheQuestion() {
    var model = new ExtendedModelMap();
    var failure =
        new ValidationFailedException(
            List.of(
                new FieldViolation("questions[2].options", "REQUIRED"),
                new FieldViolation("questions[2].options[1]", "DUPLICATE"),
                new FieldViolation("questions[0].fieldParameter", "INVALID_LANGUAGE"),
                new FieldViolation("questions[1].type", "TYPE_NOT_FOR_FIELD"),
                new FieldViolation("questions", "TOO_MANY"),
                new FieldViolation("questions[3].prompt", "DUPLICATE")));

    controller.invalid(failure, model);

    assertThat(model.get("errors"))
        .isEqualTo(
            List.of(
                "Una pregunta de opción lleva de 2 a 10 opciones distintas, una por línea.",
                "Una pregunta repite una opción.",
                "Lo que completa el dato del perfil (habilidad, idioma o país) no es un código de"
                    + " idioma válido (por ejemplo es).",
                "Una pregunta que se prellena desde el perfil toma el tipo de ese dato.",
                "Una vacante admite como mucho 20 preguntas.",
                "Esa pregunta ya está en el formulario, o ya hay otra que se prellena con el mismo"
                    + " dato."));
  }
}
