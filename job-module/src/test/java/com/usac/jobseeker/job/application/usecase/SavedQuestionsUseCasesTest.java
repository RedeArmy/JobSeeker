package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions.ErasePersonalSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsService;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsService;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.RemoveSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.SaveQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.UpdateSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany.MoveSavedQuestionsToCompanyService;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.SavedQuestionsAccountEventsConsumer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las preguntas guardadas, de empresa o personales (BR-APPQ-12; TDD de job §10.9, sub-paso 3). */
class SavedQuestionsUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final InMemorySavedQuestions saved = new InMemorySavedQuestions();
  private final InMemoryStandardQuestions standard = new InMemoryStandardQuestions();
  private final QuestionOrigins origins = new QuestionOrigins(standard, saved, f.successions);
  private final Set<AccountId> pilot = new HashSet<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final UUID acme = UUID.randomUUID();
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
  private final ManageSavedQuestionsService manage =
      new ManageSavedQuestionsService(
          saved,
          origins,
          f.change,
          new ManageSavedQuestionsService.Effects(flags, audit::add, f.clock(), UUID::randomUUID),
          3);
  private final ListSavedQuestionsService list =
      new ListSavedQuestionsService(
          saved, origins, f.change, flags, (u, o) -> f.metrics.add(u + ":" + o), 3);
  private final ManageApplicationQuestionsService postingQuestions =
      new ManageApplicationQuestionsService(
          new ApplicationQuestionsUseCasesTest.Questions(), origins, f.change, flags, f.clock());
  private final SavedQuestionsAccountEventsConsumer consumer =
      new SavedQuestionsAccountEventsConsumer(
          new MoveSavedQuestionsToCompanyService(saved, (u, o) -> f.metrics.add(u + ":" + o)),
          new ErasePersonalSavedQuestionsService(saved, (u, o) -> f.metrics.add(u + ":" + o)));

  private static final ApplicationQuestionDraft WHY =
      new ApplicationQuestionDraft(
          QuestionType.TEXT, "¿Por qué te interesa?", true, null, null, null, null);
  private static final ApplicationQuestionDraft JAVA =
      new ApplicationQuestionDraft(
          null, "¿Has usado Java?", false, null, ProfileField.SKILL, "Java", null);

  SavedQuestionsUseCasesTest() {
    pilot.add(f.owner);
    pilot.add(f.stranger);
  }

  private void joins(AccountId account, UUID company) {
    f.successions.plans.put(
        account, new SuccessionPort.Plan(Optional.of(company), Optional.empty()));
  }

  private OutboxEvent event(String type, AccountId account, String payload) {
    return new OutboxEvent(UUID.randomUUID(), "account", account.value(), 1, type, 1, payload, "t");
  }

  @Test
  void withoutACompanyTheBankIsPersonalAndOnlyItsOwnerSeesIt() {
    SavedQuestion mine = manage.save(new SaveQuestionCommand(f.owner, WHY));

    assertThat(mine.companyId()).isEmpty();
    var view = list.execute(f.owner);
    assertThat(view.questions()).containsExactly(mine);
    assertThat(view.company()).isFalse();
    assertThat(view.configurable()).isTrue();
    assertThat(list.execute(f.stranger).questions()).isEmpty();
    var foreign = new RemoveSavedQuestionCommand(f.stranger, mine.id(), 0);
    assertThatThrownBy(() -> manage.remove(foreign)).isInstanceOf(NotFoundException.class);
    assertThat(audit)
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.action()).isEqualTo("SAVED_QUESTION_CREATED");
              // BR-DATA-01: de qué bolsa, nunca el texto.
              assertThat(a.details())
                  .containsExactlyEntriesOf(java.util.Map.of("bank", "PERSONAL"));
            });
  }

  // ADR-0024 no tiene roles: todo miembro activo cambia las de su empresa.
  @Test
  void membersOfACompanyShareItsBankAndEditWithTheVersionTheySaw() {
    joins(f.owner, acme);
    joins(f.stranger, acme);
    SavedQuestion shared = manage.save(new SaveQuestionCommand(f.owner, WHY));

    SavedQuestion edited =
        manage.update(new UpdateSavedQuestionCommand(f.stranger, shared.id(), 0, JAVA));

    assertThat(edited.question().type()).isEqualTo(QuestionType.YES_NO);
    assertThat(edited.version()).isEqualTo(1);
    assertThat(list.execute(f.owner).questions()).containsExactly(edited);
    assertThat(list.execute(f.owner).company()).isTrue();
    var stale = new UpdateSavedQuestionCommand(f.owner, shared.id(), 0, WHY);
    assertThatThrownBy(() -> manage.update(stale)).isInstanceOf(StaleStateException.class);
    manage.remove(new RemoveSavedQuestionCommand(f.owner, shared.id(), 1));
    assertThat(saved.rows).isEmpty();
    assertThat(audit)
        .extracting(AuditEntry::action)
        .containsExactly(
            "SAVED_QUESTION_CREATED", "SAVED_QUESTION_UPDATED", "SAVED_QUESTION_DELETED");
  }

  @Test
  void aFullBankAndAnInvalidQuestionAreRejected() {
    manage.save(new SaveQuestionCommand(f.owner, WHY));
    manage.save(new SaveQuestionCommand(f.owner, JAVA));
    manage.save(new SaveQuestionCommand(f.owner, WHY));

    var fourth = new SaveQuestionCommand(f.owner, WHY);
    assertThatThrownBy(() -> manage.save(fourth))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e -> assertThat(e.violations().getFirst().code()).isEqualTo("TOO_MANY"));
    assertThat(list.execute(f.owner).full()).isTrue();
    var choiceWithoutOptions =
        new SaveQuestionCommand(
            f.stranger,
            new ApplicationQuestionDraft(
                QuestionType.SINGLE_CHOICE, "¿Turno?", false, null, null, null, null));
    assertThatThrownBy(() -> manage.save(choiceWithoutOptions))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .containsExactly("options:REQUIRED"));
  }

  // ADR-0033: sin la bandera, cambiar la bolsa no existe; leerla sí.
  @Test
  void withoutTheFlagTheBankIsReadOnly() {
    pilot.clear();

    var save = new SaveQuestionCommand(f.owner, WHY);
    assertThatThrownBy(() -> manage.save(save)).isInstanceOf(NotFoundException.class);
    assertThat(list.execute(f.owner).configurable()).isFalse();
  }

  // BR-APPQ-11 y 12: una copia nueva viene de la bolsa que se ve; una que la vacante ya tenía se
  // conserva aunque su pregunta ya no esté.
  @Test
  void aPostingCopiesFromTheVisibleBankAndKeepsOldCopies() {
    SavedQuestion mine = manage.save(new SaveQuestionCommand(f.owner, JAVA));
    SavedQuestion theirs = manage.save(new SaveQuestionCommand(f.stranger, WHY));
    var draft = f.draft();

    ApplicationQuestionsView copied =
        postingQuestions.execute(
            new ManageApplicationQuestionsCommand(
                f.owner, draft.posting().id(), draft.posting().version(), List.of(mine.copy())));

    assertThat(copied.questions().getFirst().origin()).isEqualTo(QuestionOrigin.SAVED);
    assertThat(copied.questions().getFirst().fieldParameter()).isEqualTo("Java");
    var foreign =
        new ManageApplicationQuestionsCommand(
            f.owner,
            draft.posting().id(),
            copied.posting().version(),
            List.of(mine.copy(), theirs.copy()));
    assertThatThrownBy(() -> postingQuestions.execute(foreign))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .containsExactly("questions[1].originId:UNKNOWN"));
    manage.remove(new RemoveSavedQuestionCommand(f.owner, mine.id(), 0));
    ApplicationQuestionsView resent =
        postingQuestions.execute(
            new ManageApplicationQuestionsCommand(
                f.owner,
                draft.posting().id(),
                copied.posting().version(),
                List.of(mine.copy(), WHY)));
    assertThat(resent.questions()).hasSize(2);
  }

  // Al entrar en una empresa las personales pasan a ella; al anonimizar se borran las personales
  // que queden, y las de la empresa se quedan con la empresa.
  @Test
  void savedQuestionsFollowTheirAccountThroughTheEvents() {
    SavedQuestion before = manage.save(new SaveQuestionCommand(f.owner, WHY));
    String joined = "{\"accountId\":\"" + f.owner + "\",\"companyId\":\"" + acme + "\"}";

    consumer.consume(event("company.member_joined", f.owner, joined));
    consumer.consume(event("company.member_joined", f.owner, joined));

    assertThat(saved.rows.get(before.id()).companyId()).contains(acme);
    assertThat(f.metrics)
        .contains(
            "move_saved_questions_to_company:moved", "move_saved_questions_to_company:nothing");
    SavedQuestion personal = manage.save(new SaveQuestionCommand(f.stranger, JAVA));
    consumer.consume(event("account.anonymized", f.stranger, "{}"));
    consumer.consume(event("account.anonymized", f.owner, "{}"));
    assertThat(saved.rows).containsOnlyKeys(before.id());
    assertThat(saved.rows).doesNotContainKey(personal.id());
    consumer.consume(event("company.member_joined", f.owner, "{roto"));
    assertThat(consumer.handles("company.member_left")).isFalse();
    assertThat(consumer.name()).isEqualTo("job-saved-questions");
  }
}
