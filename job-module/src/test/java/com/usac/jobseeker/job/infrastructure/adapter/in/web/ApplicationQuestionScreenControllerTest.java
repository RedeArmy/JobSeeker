package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.SavedQuestionsView;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.RemoveSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.SaveQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.UpdateSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionLinkSuggestions;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
  private final List<String> asked = new ArrayList<>();
  private QuestionLinkSuggestions suggestion =
      new QuestionLinkSuggestions(
          true,
          List.of(
              new QuestionLinkSuggestions.Suggested(ProfileField.DESIRED_MODALITY, 0.71),
              new QuestionLinkSuggestions.Suggested(ProfileField.LANGUAGE_PROFICIENCY, 0.62)));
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

  private final StandardQuestion start =
      new StandardQuestion(
          UUID.randomUUID(),
          "start-date",
          new StandardQuestion.Content(
              QuestionCategory.AVAILABILITY,
              QuestionType.SINGLE_CHOICE,
              "¿Cuándo podrías empezar?",
              List.of("Ya", "En un mes"),
              null),
          true,
          StandardQuestion.Source.SEED,
          0);
  private final StandardQuestion language =
      new StandardQuestion(
          UUID.randomUUID(),
          "language-level",
          new StandardQuestion.Content(
              QuestionCategory.LANGUAGES,
              QuestionType.SINGLE_CHOICE,
              "¿Qué nivel tienes en el idioma?",
              null,
              ProfileField.LANGUAGE_PROFICIENCY),
          true,
          StandardQuestion.Source.SEED,
          0);

  private ApplicationQuestionsView view() {
    return new ApplicationQuestionsView(posting(), stored, configurable);
  }

  private final List<SavedQuestion> savedBank = new ArrayList<>();
  private final List<Object> savedChanges = new ArrayList<>();
  private final ManageSavedQuestionsUseCase manageSaved =
      new ManageSavedQuestionsUseCase() {
        @Override
        public SavedQuestion save(SaveQuestionCommand command) {
          savedChanges.add(command);
          SavedQuestion q =
              new SavedQuestion(
                  UUID.randomUUID(),
                  Optional.empty(),
                  command.recruiter(),
                  ApplicationQuestions.single(command.question()),
                  0);
          savedBank.add(q);
          return q;
        }

        @Override
        public SavedQuestion update(UpdateSavedQuestionCommand command) {
          throw new UnsupportedOperationException();
        }

        @Override
        public void remove(RemoveSavedQuestionCommand command) {
          savedChanges.add(command);
          savedBank.removeIf(q -> q.id().equals(command.id()));
        }
      };

  private final ManagePage page =
      new ManagePage(
          query -> new JobPostingView(posting(), List.of(), true),
          query -> new EligibilityRulesView(posting(), List.of()),
          query -> List.of(),
          query -> view(),
          recruiter -> List.of(start, language),
          recruiter -> new SavedQuestionsView(savedBank, true, true, false));

  private final ApplicationQuestionScreenController controller =
      new ApplicationQuestionScreenController(
          query -> view(),
          command -> {
            changes.add(command);
            stored = ApplicationQuestions.of(command.questions());
            return view();
          },
          recruiter -> List.of(start, language),
          recruiter -> new SavedQuestionsView(savedBank, true, true, false),
          manageSaved,
          command -> {
            asked.add(command.prompt());
            return suggestion;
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
    assertThat(model).containsEntry("notice", "Pregunta añadida.");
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

  // BR-APPQ-10/11: la bolsa se ofrece agrupada y la copia recuerda de dónde vino.
  @Test
  void aBankQuestionIsCopiedWithWhatTheRecruiterChoseAndItsOrigin() {
    var model = new ExtendedModelMap();

    controller.copy(
        principal,
        id,
        new ApplicationQuestionScreenController.CopyForm(
            "standard:" + language.id(), true, " en ", 1L),
        model);

    ApplicationQuestionDraft added = changes.getFirst().questions().get(2);
    assertThat(added.field()).isEqualTo(ProfileField.LANGUAGE_PROFICIENCY);
    assertThat(added.fieldParameter()).isEqualTo("en");
    assertThat(added.required()).isTrue();
    assertThat(added.origin()).isEqualTo(QuestionOrigin.STANDARD);
    assertThat(added.originId()).isEqualTo(language.id());
    assertThat(model).containsEntry("notice", "Pregunta añadida de la bolsa.");
    @SuppressWarnings("unchecked")
    var bank = (Map<String, List<ManagePage.BankOption>>) model.get("bank");
    assertThat(bank.keySet()).containsExactly("Idiomas", "Disponibilidad");
    assertThat(bank.get("Idiomas").getFirst().label())
        .isEqualTo(
            "¿Qué nivel tienes en el idioma? — se prellena con: Nivel de un idioma (código, p. ej. en)");
    @SuppressWarnings("unchecked")
    var lines = (List<ManagePage.QuestionLine>) model.get("questions");
    assertThat(lines.get(2).copied()).isTrue();
    assertThat(lines.getFirst().copied()).isFalse();
  }

  // BR-APPQ-12: guardar no cambia la vacante; la guardada se ofrece primero y se copia como se
  // guardó, recordando su origen.
  @Test
  void aPostingQuestionIsSavedOfferedFirstCopiedAsSavedAndRemoved() {
    var model = new ExtendedModelMap();

    controller.save(principal, id, 1, model);

    assertThat(changes).isEmpty();
    assertThat(model).containsEntry("notice", "Pregunta guardada en la bolsa.");
    SavedQuestion java = savedBank.getFirst();
    assertThat(java.question().fieldParameter()).isEqualTo("Java");
    @SuppressWarnings("unchecked")
    var bank = (Map<String, List<ManagePage.BankOption>>) model.get("bank");
    assertThat(bank.keySet().iterator().next()).isEqualTo("Guardadas en tu empresa");
    assertThat(bank.get("Guardadas en tu empresa").getFirst().id()).isEqualTo("saved:" + java.id());
    @SuppressWarnings("unchecked")
    var lines = (List<ManagePage.SavedLine>) model.get("saved");
    assertThat(lines.getFirst().label())
        .isEqualTo("¿Has usado Java? — se prellena con la habilidad Java");

    // La vacante ya no la tiene: volver a añadirla desde la bolsa no la repite.
    stored = stored.subList(0, 1);
    controller.copy(
        principal,
        id,
        new ApplicationQuestionScreenController.CopyForm(
            "saved:" + java.id(), null, "ignorado", 1L),
        new ExtendedModelMap());
    ApplicationQuestionDraft added = changes.getFirst().questions().get(1);
    assertThat(added.origin()).isEqualTo(QuestionOrigin.SAVED);
    assertThat(added.fieldParameter()).isEqualTo("Java");

    controller.unsave(principal, id, java.id().toString(), 0L, model);
    assertThat(savedBank).isEmpty();
    assertThat(model).containsEntry("notice", "Pregunta quitada de la bolsa.");
    assertThatThrownBy(() -> controller.save(principal, id, 5, model))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> controller.unsave(principal, id, "x", 0L, model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aQuestionNoLongerInTheBankIsRejectedWithoutChangingAnything() {
    var form =
        new ApplicationQuestionScreenController.CopyForm(
            UUID.randomUUID().toString(), null, null, 1L);
    var model = new ExtendedModelMap();

    assertThatThrownBy(() -> controller.copy(principal, id, form, model))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(changes).isEmpty();
    assertThat(
            controller.invalid(
                new ValidationFailedException(List.of(new FieldViolation("standardId", "UNKNOWN"))),
                model))
        .isEqualTo("job/manage :: errors");
    assertThat(model)
        .containsEntry(
            "errors",
            List.of("Esa pregunta ya no está en la bolsa. Recarga la página y elige otra."));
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

    assertThat(model).containsEntry("questionsConfigurable", false);
    assertThat((List<?>) model.get("questions")).hasSize(2);
    assertThat(model).containsEntry("questionsFull", false);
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

    assertThat(model)
        .containsEntry(
            "errors",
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

  // BR-APPQ-04: sugerir no cambia nada; aceptar vincula con origen AI_SUGGESTED_ACCEPTED.
  @Test
  void aSuggestedLinkIsShownUnderItsQuestionAndOnlyAppliedWhenAccepted() {
    var model = new ExtendedModelMap();

    controller.suggestLink(principal, id, 0, model);

    assertThat(asked).containsExactly("¿Por qué te interesa?");
    assertThat(changes).isEmpty();
    var shown = (ApplicationQuestionScreenController.LinkSuggestions) model.get("linkSuggestions");
    assertThat(shown.position()).isZero();
    assertThat(shown.choices())
        .extracting(
            ApplicationQuestionScreenController.LinkChoice::field,
            ApplicationQuestionScreenController.LinkChoice::needsParameter)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("DESIRED_MODALITY", false),
            org.assertj.core.groups.Tuple.tuple("LANGUAGE_PROFICIENCY", true));
    // Una pregunta ya vinculada no pide sugerencia.
    assertThatThrownBy(() -> controller.suggestLink(principal, id, 1, new ExtendedModelMap()))
        .isInstanceOf(StaleStateException.class);

    controller.acceptLink(
        principal, id, 0, ProfileField.LANGUAGE_PROFICIENCY, " en ", 1L, new ExtendedModelMap());

    ApplicationQuestion linked = stored.get(0);
    assertThat(linked.field()).isEqualTo(ProfileField.LANGUAGE_PROFICIENCY);
    assertThat(linked.fieldParameter()).isEqualTo("en");
    assertThat(linked.mappingSource()).isEqualTo(MappingSource.AI_SUGGESTED_ACCEPTED);
    assertThat(linked.type()).isEqualTo(QuestionType.SINGLE_CHOICE);
    assertThat(linked.required()).isTrue();
  }
}
