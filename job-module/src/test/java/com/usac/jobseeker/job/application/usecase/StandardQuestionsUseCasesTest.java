package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsService;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.CreateStandardQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsService;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionStatusCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.UpdateStandardQuestionCommand;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La bolsa de preguntas estándar (BR-APPQ-10; TDD de job §10.9, sub-paso 2). */
class StandardQuestionsUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final InMemoryStandardQuestions bank = new InMemoryStandardQuestions();
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final Set<AccountId> pilot = new HashSet<>(Set.of(operator));
  private final List<AuditEntry> audit = new ArrayList<>();
  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return FeatureFlags.APPLICATION_QUESTIONS.equals(flag) && pilot.contains(account);
        }
      };
  private final ManageStandardQuestionsService manage =
      new ManageStandardQuestionsService(
          bank,
          new ManageStandardQuestionsService.Guards(operator::equals, flags),
          audit::add,
          (u, o) -> f.metrics.add(u + ":" + o),
          f.clock(),
          UUID::randomUUID);
  private final ListStandardQuestionsService list =
      new ListStandardQuestionsService(bank, f.change, (u, o) -> f.metrics.add(u + ":" + o));

  private static final StandardQuestionDraft START =
      new StandardQuestionDraft(
          QuestionCategory.AVAILABILITY,
          QuestionType.SINGLE_CHOICE,
          "¿Cuándo podrías empezar?",
          List.of("Ya", "En un mes"),
          null);

  @Test
  void anOperatorAddsAQuestionThatRecruitersSeeAndTheAuditHasNoText() {
    StandardQuestion created = manage.create(new CreateStandardQuestionCommand(operator, START));

    assertThat(created.source()).isEqualTo(StandardQuestion.Source.OPERATOR);
    assertThat(created.key()).startsWith("operator-");
    assertThat(list.execute(f.owner)).containsExactly(created);
    assertThat(audit)
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.action()).isEqualTo("STANDARD_QUESTION_CREATED");
              assertThat(a.targetId()).isEqualTo(created.id());
              // BR-DATA-01: el texto lo escribe una persona; la auditoría no lo copia.
              assertThat(a.details()).isEmpty();
            });
  }

  @Test
  void retiringHidesItFromRecruitersButKeepsItAndRestoringBringsItBack() {
    StandardQuestion created = manage.create(new CreateStandardQuestionCommand(operator, START));

    StandardQuestion retired =
        manage.retire(new StandardQuestionStatusCommand(operator, created.id(), 0));

    assertThat(retired.active()).isFalse();
    assertThat(retired.version()).isEqualTo(1);
    assertThat(list.execute(f.owner)).isEmpty();
    assertThat(manage.list(operator).questions()).containsExactly(retired);
    StandardQuestion again =
        manage.retire(new StandardQuestionStatusCommand(operator, created.id(), 1));
    assertThat(again).isEqualTo(retired);
    StandardQuestion restored =
        manage.restore(new StandardQuestionStatusCommand(operator, created.id(), 1));
    assertThat(restored.active()).isTrue();
    assertThat(audit)
        .extracting(AuditEntry::action)
        .containsExactly(
            "STANDARD_QUESTION_CREATED", "STANDARD_QUESTION_RETIRED", "STANDARD_QUESTION_RESTORED");
  }

  @Test
  void anEditNeedsTheVersionThatWasSeenAndValidContent() {
    StandardQuestion created = manage.create(new CreateStandardQuestionCommand(operator, START));
    var linked =
        new StandardQuestionDraft(
            QuestionCategory.LANGUAGES,
            null,
            "¿Qué nivel de inglés tienes?",
            null,
            ProfileField.LANGUAGE_PROFICIENCY);

    StandardQuestion edited =
        manage.update(new UpdateStandardQuestionCommand(operator, created.id(), 0, linked));

    assertThat(edited.content().type()).isEqualTo(QuestionType.SINGLE_CHOICE);
    assertThat(edited.content().options()).isEmpty();
    assertThat(edited.version()).isEqualTo(1);
    var stale = new UpdateStandardQuestionCommand(operator, created.id(), 0, START);
    assertThatThrownBy(() -> manage.update(stale)).isInstanceOf(StaleStateException.class);
    var oneOption =
        new UpdateStandardQuestionCommand(
            operator,
            created.id(),
            1,
            new StandardQuestionDraft(
                null, QuestionType.MULTIPLE_CHOICE, " ", List.of("Sola"), null));
    assertThatThrownBy(() -> manage.update(oneOption))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .contains("category:REQUIRED", "prompt:REQUIRED", "options:REQUIRED"));
    var unknown = new UpdateStandardQuestionCommand(operator, UUID.randomUUID(), 0, START);
    assertThatThrownBy(() -> manage.update(unknown)).isInstanceOf(NotFoundException.class);
  }

  // BR-ACCT-11: para quien no es operador la bolsa de los operadores no existe; ADR-0033: tampoco
  // la escribe un operador sin la bandera.
  @Test
  void onlyAPilotOperatorWritesAndOnlyRecruitersRead() {
    var notOperator = new CreateStandardQuestionCommand(f.owner, START);
    assertThatThrownBy(() -> manage.create(notOperator)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> manage.list(f.owner)).isInstanceOf(NotFoundException.class);
    pilot.clear();
    var withoutFlag = new CreateStandardQuestionCommand(operator, START);
    assertThatThrownBy(() -> manage.create(withoutFlag)).isInstanceOf(NotFoundException.class);
    assertThat(manage.list(operator).questions()).isEmpty();
    assertThat(manage.list(operator).configurable()).isFalse();
    assertThatThrownBy(() -> list.execute(operator))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(audit).isEmpty();
  }

  // BR-APPQ-11: copiar deja lo que decide el reclutador y recuerda de dónde vino.
  @Test
  void aCopyLeavesRequiredAndTheParameterToTheRecruiterAndRemembersItsOrigin() {
    StandardQuestion created = manage.create(new CreateStandardQuestionCommand(operator, START));

    var copy = created.content().copy(created.id(), true, null);

    assertThat(copy.prompt()).isEqualTo("¿Cuándo podrías empezar?");
    assertThat(copy.options()).containsExactly("Ya", "En un mes");
    assertThat(copy.required()).isTrue();
    assertThat(copy.originId()).isEqualTo(created.id());
  }
}
