package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.SavedQuestionsView;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.RemoveSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.SaveQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.UpdateSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.CreateStandardQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionBank;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionStatusCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.UpdateStandardQuestionCommand;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las APIs de la bolsa estándar y de las preguntas guardadas solo traducen (BR-APPQ-10 a 12). */
class BankControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> commands = new ArrayList<>();

  private final StandardQuestion standard =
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
          3);

  private final StandardQuestionsController standards =
      new StandardQuestionsController(
          recruiter -> List.of(standard),
          new com.usac.jobseeker.job.application.usecase.managestandardquestions
              .ManageStandardQuestionsUseCase() {
            @Override
            public StandardQuestionBank list(AccountId operator) {
              return new StandardQuestionBank(List.of(standard), true);
            }

            @Override
            public StandardQuestion create(CreateStandardQuestionCommand command) {
              commands.add(command);
              return standard;
            }

            @Override
            public StandardQuestion update(UpdateStandardQuestionCommand command) {
              commands.add(command);
              return standard;
            }

            @Override
            public StandardQuestion retire(StandardQuestionStatusCommand command) {
              commands.add(command);
              return standard;
            }

            @Override
            public StandardQuestion restore(StandardQuestionStatusCommand command) {
              commands.add(command);
              return standard;
            }
          });

  private final SavedQuestion saved =
      new SavedQuestion(
          UUID.randomUUID(),
          Optional.empty(),
          new AccountId(caller),
          new ApplicationQuestion(
              QuestionType.TEXT, "¿Por qué nosotros?", true, List.of(), null, null, null),
          2);

  private final SavedQuestionsController savedQuestions =
      new SavedQuestionsController(
          recruiter -> new SavedQuestionsView(List.of(saved), false, true, false),
          new com.usac.jobseeker.job.application.usecase.managesavedquestions
              .ManageSavedQuestionsUseCase() {
            @Override
            public SavedQuestion save(SaveQuestionCommand command) {
              commands.add(command);
              return saved;
            }

            @Override
            public SavedQuestion update(UpdateSavedQuestionCommand command) {
              commands.add(command);
              return saved;
            }

            @Override
            public void remove(RemoveSavedQuestionCommand command) {
              commands.add(command);
            }
          });

  private static StandardQuestionsContract.Write standardWrite(Long version) {
    return new StandardQuestionsContract.Write(
        QuestionCategory.AVAILABILITY,
        QuestionType.SINGLE_CHOICE,
        "¿Cuándo?",
        List.of("a", "b"),
        null,
        version);
  }

  private static SavedQuestionsContract.Write savedWrite(Long version) {
    return new SavedQuestionsContract.Write(
        new ApplicationQuestionsContract.Question(
            QuestionType.TEXT, "¿Por qué?", true, null, null, null, null, null, null),
        version);
  }

  @Test
  void standardQuestionsAreListedForRecruitersAndOperators() {
    assertThat(standards.standardQuestions(principal))
        .singleElement()
        .satisfies(q -> assertThat(q.prompt()).isEqualTo("¿Cuándo podrías empezar?"));
    var bank = standards.allStandardQuestions(principal);
    assertThat(bank.configurable()).isTrue();
    assertThat(bank.questions()).hasSize(1);
  }

  @Test
  void anOperatorCreatesUpdatesRetiresAndRestoresStandardQuestions() {
    standards.createStandardQuestion(principal, standardWrite(null));
    standards.updateStandardQuestion(principal, standard.id().toString(), standardWrite(3L));
    var version = new StandardQuestionsContract.Version(3L);
    standards.retireStandardQuestion(principal, standard.id().toString(), version);
    standards.restoreStandardQuestion(principal, standard.id().toString(), version);

    assertThat(commands).hasSize(4).allSatisfy(c -> assertThat(c.toString()).isNotEmpty());
  }

  @Test
  void aMalformedIdDoesNotExistAndAMissingVersionIsRefused() {
    var version = new StandardQuestionsContract.Version(3L);
    var write = standardWrite(3L);

    assertThatThrownBy(() -> standards.updateStandardQuestion(principal, "x", write))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> standards.retireStandardQuestion(principal, "x", version))
        .isInstanceOf(NotFoundException.class);
    String id = standard.id().toString();
    assertThatThrownBy(() -> standards.restoreStandardQuestion(principal, id, null))
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  void savedQuestionsAreListedSavedUpdatedAndRemoved() {
    var bank = savedQuestions.savedQuestions(principal);
    assertThat(bank.configurable()).isTrue();
    assertThat(bank.company()).isFalse();
    assertThat(bank.questions().get(0).question().prompt()).isEqualTo("¿Por qué nosotros?");

    savedQuestions.saveQuestion(principal, savedWrite(null));
    savedQuestions.updateSavedQuestion(principal, saved.id().toString(), savedWrite(2L));
    savedQuestions.removeSavedQuestion(principal, saved.id().toString(), 2L);

    assertThat(commands).hasSize(3);
  }

  @Test
  void aSavedQuestionWithAMalformedIdDoesNotExistAndAMissingBodyReachesTheDomain() {
    var write = savedWrite(1L);

    assertThatThrownBy(() -> savedQuestions.updateSavedQuestion(principal, "x", write))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> savedQuestions.removeSavedQuestion(principal, "x", 1L))
        .isInstanceOf(NotFoundException.class);
    savedQuestions.saveQuestion(principal, new SavedQuestionsContract.Write(null, null));
    assertThat(commands).singleElement().isInstanceOf(SaveQuestionCommand.class);
  }
}
