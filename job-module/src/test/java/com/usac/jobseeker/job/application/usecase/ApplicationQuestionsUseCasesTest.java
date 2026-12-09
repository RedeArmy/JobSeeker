package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsStorePort;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsService;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsService;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Configurar y leer las preguntas de postulación de una vacante (TDD de job §10.9, sub-paso 1). */
class ApplicationQuestionsUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final Questions store = new Questions();
  private final InMemoryStandardQuestions bank = new InMemoryStandardQuestions();
  private final InMemorySavedQuestions saved = new InMemorySavedQuestions();
  private final Set<AccountId> pilot = new HashSet<>();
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
  private final ManageApplicationQuestionsService manage =
      new ManageApplicationQuestionsService(
          store, new QuestionOrigins(bank, saved, f.successions), f.change, flags, f.clock());
  private final GetApplicationQuestionsService get =
      new GetApplicationQuestionsService(
          store, f.change, flags, (u, o) -> f.metrics.add(u + ":" + o));

  private static final ApplicationQuestionDraft YEARS =
      new ApplicationQuestionDraft(
          null,
          "¿Cuántos años de experiencia tienes?",
          true,
          null,
          ProfileField.YEARS_OF_EXPERIENCE,
          null,
          null);
  private static final ApplicationQuestionDraft WHY =
      new ApplicationQuestionDraft(
          QuestionType.TEXT, "¿Por qué te interesa?", false, null, null, null, null);

  ApplicationQuestionsUseCasesTest() {
    pilot.add(f.owner);
  }

  private ApplicationQuestionsView replace(
      JobPostingView view, ApplicationQuestionDraft... drafts) {
    return manage.execute(
        new ManageApplicationQuestionsCommand(
            f.owner, view.posting().id(), view.posting().version(), List.of(drafts)));
  }

  @Test
  void theOwnerReplacesTheQuestionsAdvancingTheVersionWithoutAnEvent() {
    JobPostingView published = JobStates.published(f);
    int eventsBefore = f.events.size();

    ApplicationQuestionsView replaced = replace(published, YEARS, WHY);

    assertThat(replaced.questions())
        .extracting(ApplicationQuestion::type)
        .containsExactly(QuestionType.NUMBER, QuestionType.TEXT);
    assertThat(replaced.posting().version()).isEqualTo(published.posting().version() + 1);
    // BR-APPQ-08: las preguntas no deciden nada ni tocan el score; nadie tiene que enterarse.
    assertThat(f.events).hasSize(eventsBefore);
    ApplicationQuestionsView read =
        get.execute(new GetApplicationQuestionsQuery(f.owner, published.posting().id()));
    assertThat(read.questions()).isEqualTo(replaced.questions());
    assertThat(read.configurable()).isTrue();
  }

  @Test
  void sendingTheSameSetChangesNothing() {
    ApplicationQuestionsView first = replace(f.draft(), WHY);
    ApplicationQuestionsView again =
        manage.execute(
            new ManageApplicationQuestionsCommand(
                f.owner, first.posting().id(), first.posting().version(), List.of(WHY)));

    assertThat(again.posting().version()).isEqualTo(first.posting().version());
    assertThat(f.metrics).contains("manage_application_questions:unchanged");
  }

  // BR-APPQ-11: la copia recuerda su origen, que tiene que existir aunque ya esté retirado.
  @Test
  void aCopyKeepsItsOriginWhichMustExistInTheBank() {
    UUID standard = UUID.randomUUID();
    bank.create(
        new StandardQuestion(
            standard,
            "motivation",
            new StandardQuestion.Content(
                QuestionCategory.MOTIVATION, QuestionType.TEXT, "¿Por qué?", null, null),
            false,
            StandardQuestion.Source.SEED,
            0),
        f.clock().instant());
    var copy =
        new ApplicationQuestionDraft(
            QuestionType.TEXT,
            "¿Por qué este puesto?",
            false,
            null,
            null,
            null,
            null,
            QuestionOrigin.STANDARD,
            standard);

    ApplicationQuestionsView replaced = replace(f.draft(), copy);

    assertThat(replaced.questions().getFirst().origin()).isEqualTo(QuestionOrigin.STANDARD);
    assertThat(replaced.questions().getFirst().originId()).isEqualTo(standard);
    var unknown =
        new ApplicationQuestionDraft(
            QuestionType.TEXT,
            "¿Otra?",
            false,
            null,
            null,
            null,
            null,
            QuestionOrigin.STANDARD,
            UUID.randomUUID());
    var saved2 =
        new ApplicationQuestionDraft(
            QuestionType.TEXT,
            "¿Guardada?",
            false,
            null,
            null,
            null,
            null,
            QuestionOrigin.SAVED,
            UUID.randomUUID());
    var command =
        new ManageApplicationQuestionsCommand(
            f.owner,
            replaced.posting().id(),
            replaced.posting().version(),
            List.of(copy, unknown, saved2));
    assertThatThrownBy(() -> manage.execute(command))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .containsExactly(
                        "questions[1].originId:UNKNOWN", "questions[2].originId:UNKNOWN"));
  }

  // ADR-0033: con la bandera apagada, configurar no existe, pero leer sí.
  @Test
  void withTheFlagOffConfiguringDoesNotExistButReadingDoes() {
    JobPostingView draft = f.draft();
    replace(draft, WHY);
    pilot.clear();
    JobPostingView current = f.draft();
    var command =
        new ManageApplicationQuestionsCommand(
            f.owner, current.posting().id(), current.posting().version(), List.of(YEARS));

    assertThatThrownBy(() -> manage.execute(command)).isInstanceOf(NotFoundException.class);
    assertThat(f.metrics).contains("manage_application_questions:disabled");
    ApplicationQuestionsView read =
        get.execute(new GetApplicationQuestionsQuery(f.owner, draft.posting().id()));
    assertThat(read.configurable()).isFalse();
    assertThat(read.questions()).hasSize(1);
  }

  @Test
  void anotherRecruitersPostingDoesNotExistAndANonRecruiterIsForbidden() {
    JobPostingView draft = f.draft();
    pilot.add(f.stranger);
    var byStranger =
        new ManageApplicationQuestionsCommand(
            f.stranger, draft.posting().id(), draft.posting().version(), List.of());
    AccountId candidate = new AccountId(UUID.randomUUID());
    var byCandidate =
        new ManageApplicationQuestionsCommand(
            candidate, draft.posting().id(), draft.posting().version(), List.of());

    assertThatThrownBy(() -> manage.execute(byStranger)).isInstanceOf(NotFoundException.class);
    var query = new GetApplicationQuestionsQuery(f.stranger, draft.posting().id());
    assertThatThrownBy(() -> get.execute(query)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> manage.execute(byCandidate))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void aStaleVersionAnArchivedPostingAndAnInvalidSetAreRejectedWithoutWriting() {
    JobPostingView draft = f.draft();
    JobPostingView archived = JobStates.archived(f);
    var stale =
        new ManageApplicationQuestionsCommand(
            f.owner, draft.posting().id(), draft.posting().version() + 1, List.of(WHY));
    var invalid =
        new ManageApplicationQuestionsCommand(
            f.owner, draft.posting().id(), draft.posting().version(), List.of(WHY, WHY));

    assertThatThrownBy(() -> manage.execute(stale)).isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> replace(archived, WHY)).isInstanceOf(InvalidStateException.class);
    assertThatThrownBy(() -> manage.execute(invalid)).isInstanceOf(ValidationFailedException.class);
    assertThat(store.byPosting).isEmpty();
  }

  @Test
  void aClosedPostingCanStillChangeItsQuestions() {
    JobPostingView closed = JobStates.closed(f);

    assertThat(replace(closed, WHY).questions()).hasSize(1);
  }

  /** Las preguntas guardadas en memoria, como la tabla: el orden es el de la lista. */
  static final class Questions implements ApplicationQuestionsStorePort {

    final Map<JobPostingId, List<ApplicationQuestion>> byPosting = new HashMap<>();

    @Override
    public List<ApplicationQuestion> findByPosting(JobPostingId id) {
      return byPosting.getOrDefault(id, List.of());
    }

    @Override
    public void replace(JobPostingId id, List<ApplicationQuestion> questions) {
      byPosting.put(id, List.copyOf(questions));
    }
  }
}
