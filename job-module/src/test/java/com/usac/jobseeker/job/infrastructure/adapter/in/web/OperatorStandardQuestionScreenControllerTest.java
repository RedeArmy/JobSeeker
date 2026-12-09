package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.CreateStandardQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionBank;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionStatusCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.UpdateStandardQuestionCommand;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La pantalla del operador sobre la bolsa estándar (TDD de job §10.9, sub-paso 2). */
class OperatorStandardQuestionScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> commands = new ArrayList<>();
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
          false,
          StandardQuestion.Source.SEED,
          3);

  private final ManageStandardQuestionsUseCase manage =
      new ManageStandardQuestionsUseCase() {
        @Override
        public StandardQuestionBank list(AccountId operator) {
          return new StandardQuestionBank(List.of(start), true);
        }

        @Override
        public StandardQuestion create(CreateStandardQuestionCommand command) {
          commands.add(command);
          return start;
        }

        @Override
        public StandardQuestion update(UpdateStandardQuestionCommand command) {
          commands.add(command);
          return start;
        }

        @Override
        public StandardQuestion retire(StandardQuestionStatusCommand command) {
          commands.add(command);
          return start;
        }

        @Override
        public StandardQuestion restore(StandardQuestionStatusCommand command) {
          return retire(command);
        }
      };
  private final OperatorStandardQuestionScreenController controller =
      new OperatorStandardQuestionScreenController(manage);

  @Test
  void thePageListsTheBankWithItsLabelsAndTheNotice() {
    var model = new ExtendedModelMap();

    String view = controller.page(principal, "retired", model);

    assertThat(view).isEqualTo("job/operator-standard-questions");
    @SuppressWarnings("unchecked")
    var rows = (List<OperatorStandardQuestionScreenController.Row>) model.get("rows");
    assertThat(rows)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.categoryLabel()).isEqualTo("Disponibilidad");
              assertThat(r.options()).isEqualTo("Ya\nEn un mes");
              assertThat(r.optionsShown()).isEqualTo("Ya · En un mes");
              assertThat(r.seed()).isTrue();
              assertThat(r.active()).isFalse();
            });
    assertThat(model)
        .containsEntry(
            "notice", "Pregunta retirada: ya no se ofrece, pero las copias la conservan.");
    assertThat(model).containsEntry("configurable", true);
  }

  // BR-APPQ-14: con un dato del perfil, el tipo que el formulario envía siempre se ignora.
  @Test
  void aLinkedQuestionIgnoresTheTypeSelectorAndOptionsGoOnePerLine() {
    String created =
        controller.create(
            principal,
            new OperatorStandardQuestionScreenController.QuestionForm(
                QuestionCategory.EXPERIENCE,
                QuestionType.TEXT,
                "¿Cuántos años?",
                "",
                ProfileField.YEARS_OF_EXPERIENCE,
                null));
    controller.update(
        principal,
        start.id().toString(),
        new OperatorStandardQuestionScreenController.QuestionForm(
            QuestionCategory.AVAILABILITY,
            QuestionType.SINGLE_CHOICE,
            "¿Cuándo\r\nempiezas?",
            "Ya\r\n\r\n En un mes ",
            null,
            3L));

    assertThat(created).isEqualTo("redirect:/app/operator/standard-questions?notice=created");
    var create = (CreateStandardQuestionCommand) commands.getFirst();
    assertThat(create.question().type()).isNull();
    assertThat(create.question().options()).isNull();
    var update = (UpdateStandardQuestionCommand) commands.get(1);
    assertThat(update.expectedVersion()).isEqualTo(3);
    assertThat(update.question().prompt()).isEqualTo("¿Cuándo\nempiezas?");
    assertThat(update.question().options()).containsExactly("Ya", "En un mes");
  }

  @Test
  void retiringAndRestoringCarryTheVersionThatWasSeen() {
    assertThat(controller.retire(principal, start.id().toString(), 3L)).endsWith("notice=retired");
    assertThat(controller.restore(principal, start.id().toString(), 4L))
        .endsWith("notice=restored");

    assertThat(commands)
        .extracting(c -> ((StandardQuestionStatusCommand) c).expectedVersion())
        .containsExactly(3L, 4L);
  }

  @Test
  void aRejectionRepaintsThePageWithTheReason() {
    var model = new ExtendedModelMap();

    String view =
        controller.invalid(
            principal,
            new ValidationFailedException(
                List.of(
                    new FieldViolation("category", "REQUIRED"),
                    new FieldViolation("options", "REQUIRED"))),
            model);

    assertThat(view).isEqualTo("job/operator-standard-questions");
    assertThat(model)
        .containsEntry(
            "errors",
            List.of(
                "Elegir la categoría es obligatorio.",
                "Una pregunta de opción lleva de 2 a 10 opciones distintas, una por línea."));
    assertThat(model.get("rows")).asList().hasSize(1);
    controller.stale(principal, model);
    assertThat(model.get("errors").toString()).contains("Otra persona cambió esa pregunta");
  }
}
