package com.usac.jobseeker.ats.application.usecase.submitapplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles;
import com.usac.jobseeker.ats.application.usecase.InMemoryApplicationAnswers;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.AnswerSource;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.ats.domain.model.StatusChange;
import com.usac.jobseeker.common.application.idempotency.IdempotencyKeysPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.IdempotencyKeyReusedException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Postular (tdd/ats-tracker-modules.md §9): el orden, cada regla y la idempotencia. */
class SubmitApplicationServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final UUID profile = UUID.randomUUID();
  private final UUID cv = UUID.randomUUID();

  private boolean isCandidate = true;
  private JobApplicationGatePort.Gate gate = JobApplicationGatePort.Gate.OPEN;
  private JobEligibilityPort.Eligibility eligibility =
      new JobEligibilityPort.Eligibility(false, List.of());
  private ApplicantReadinessPort.Readiness readiness =
      new ApplicantReadinessPort.Readiness(List.of(), Optional.of(profile), Optional.of(cv));
  private final Store store = new Store();
  private final Keys keys = new Keys();
  private final List<UUID> snapshots = new ArrayList<>();
  private RuntimeException snapshotFailure;
  private ApplicationFormPort.Form form = new ApplicationFormPort.Form("vacio", List.of());
  private final InMemoryApplicationAnswers answers = new InMemoryApplicationAnswers();
  private final InMemoryAnswerFiles files = new InMemoryAnswerFiles();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();

  private final ApplicationSnapshotPort snapshotPort =
      new ApplicationSnapshotPort() {
        @Override
        public void snapshotOnSubmit(AccountId account, UUID jobId, ApplicationId application) {
          if (snapshotFailure != null) {
            throw snapshotFailure;
          }
          snapshots.add(application.value());
        }

        @Override
        public void snapshotOnStageChange(
            AccountId account, UUID jobId, ApplicationId application) {
          throw new UnsupportedOperationException("postular no cambia de etapa");
        }
      };

  private final SubmitApplicationService service =
      new SubmitApplicationService(
          new SubmitApplicationService.Ports(
              new ActorCapabilityPort() {
                @Override
                public boolean isCandidate(AccountId accountId) {
                  return isCandidate;
                }

                @Override
                public boolean isRecruiter(AccountId accountId) {
                  return false;
                }
              },
              keys,
              (account, jobId) -> gate,
              (account, jobId) -> eligibility,
              account -> readiness,
              store,
              snapshotPort,
              events::add),
          new SubmitApplicationService.Forms((account, jobId) -> form, answers, files),
          (useCase, outcome) -> metrics.add(outcome),
          UUID::randomUUID,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private SubmittedApplication submit(String key) {
    return service.execute(new SubmitApplicationCommand(candidate, job, key));
  }

  @Test
  void submittingCreatesTheApplicationItsHistoryTheSnapshotAndTheEvent() {
    SubmittedApplication submitted = submit(null);

    assertThat(submitted.status()).isEqualTo("ACTIVE");
    assertThat(submitted.stage()).isEqualTo("NEW");
    assertThat(submitted.version()).isEqualTo(1);
    assertThat(submitted.appliedAt()).isEqualTo(NOW);
    assertThat(submitted.jobPostingId()).isEqualTo(job);
    Application saved = store.rows.get(submitted.applicationId());
    assertThat(saved.candidateProfileId()).isEqualTo(profile);
    assertThat(saved.candidateAccountId()).isEqualTo(candidate);
    assertThat(saved.cvFileId()).as("el CV vigente al postular").isEqualTo(cv);
    assertThat(store.history)
        .singleElement()
        .satisfies(
            change -> {
              assertThat(change.fromStatus()).isNull();
              assertThat(change.toStatus()).isEqualTo(ApplicationStatus.ACTIVE);
              assertThat(change.toStage()).isEqualTo(PipelineStage.NEW);
              assertThat(change.initiator()).isEqualTo(ChangeInitiator.CANDIDATE);
            });
    assertThat(snapshots).containsExactly(submitted.applicationId());
    assertThat(events)
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.eventType()).isEqualTo(ApplicationEvents.SUBMITTED);
              assertThat(event.aggregateType()).isEqualTo("APPLICATION");
              assertThat(event.aggregateId()).isEqualTo(submitted.applicationId());
            });
    assertThat(metrics).containsExactly("submitted");
  }

  @Test
  void withoutTheCandidateCapabilityNothingIsTouched() {
    isCandidate = false;

    assertThatThrownBy(() -> submit("clave-1")).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(keys.claimed).as("ni siquiera se reserva la clave").isEmpty();
    assertThat(metrics).containsExactly("forbidden");
  }

  @Test
  void aPostingTheCandidateCannotSeeDoesNotExist() {
    gate = JobApplicationGatePort.Gate.NOT_FOUND;

    assertThatThrownBy(() -> submit(null)).isInstanceOf(NotFoundException.class);
    assertNothingWritten("not_found");
  }

  @Test
  void aRecruiterCannotApplyToTheirOwnPosting() {
    gate = JobApplicationGatePort.Gate.OWN_JOB;

    assertThatThrownBy(() -> submit(null))
        .isInstanceOfSatisfying(
            ApplicationDeniedException.class,
            e ->
                assertThat(e.reason())
                    .isEqualTo(ApplicationDeniedException.Reason.SELF_APPLICATION));
    assertNothingWritten("self_application");
  }

  @Test
  void aClosedOrPausedPostingDoesNotAcceptApplications() {
    gate = JobApplicationGatePort.Gate.NOT_ACCEPTING;

    assertThatThrownBy(() -> submit(null)).isInstanceOf(InvalidStateException.class);
    assertNothingWritten("not_accepting");
  }

  @Test
  void whatIsMissingForBrCand01IsReturned() {
    readiness =
        new ApplicantReadinessPort.Readiness(
            List.of("CONTACT", "CV"), Optional.empty(), Optional.empty());

    assertThatThrownBy(() -> submit(null))
        .isInstanceOfSatisfying(
            ApplicationRequirementsMissingException.class,
            e -> assertThat(e.missing()).containsExactly("CONTACT", "CV"));
    assertNothingWritten("requirements_missing");
  }

  // La vacante se comprueba primero: si no existe, no importa qué le falte al perfil.
  @Test
  void theGateIsCheckedBeforeTheReadiness() {
    gate = JobApplicationGatePort.Gate.NOT_FOUND;
    readiness =
        new ApplicantReadinessPort.Readiness(List.of("CV"), Optional.empty(), Optional.empty());

    assertThatThrownBy(() -> submit(null)).isInstanceOf(NotFoundException.class);
  }

  // BR-ELIG-02/03: incumplir una regla impide postular y dice cuál; va antes que la preparación.
  @Test
  void anUnmetEligibilityRuleBlocksBeforeTheReadinessAndSaysWhich() {
    eligibility =
        new JobEligibilityPort.Eligibility(
            false, List.of(new UnmetRule("SALARY_EXPECTATION", "NOT_COMPARABLE")));
    readiness =
        new ApplicantReadinessPort.Readiness(List.of("CV"), Optional.empty(), Optional.empty());

    assertThatThrownBy(() -> submit(null))
        .isInstanceOfSatisfying(
            ApplicationNotEligibleException.class,
            denied ->
                assertThat(denied.unmet())
                    .containsExactly(new UnmetRule("SALARY_EXPECTATION", "NOT_COMPARABLE")));
    assertThat(store.rows).isEmpty();
    assertThat(events).isEmpty();
    assertThat(metrics).containsExactly("not_eligible");
  }

  // BR-ELIG-04: la que una regla le oculta no existe para él, igual que en el listado.
  @Test
  void aPostingARuleHidesFromTheCandidateDoesNotExist() {
    eligibility =
        new JobEligibilityPort.Eligibility(
            true, List.of(new UnmetRule("COUNTRY_OF_RESIDENCE", "NOT_MET")));

    assertThatThrownBy(() -> submit(null)).isInstanceOf(NotFoundException.class);
    assertThat(metrics).containsExactly("not_found");
  }

  @Test
  void anOpenApplicationToTheSamePostingIsAlreadyApplied() {
    store.open = true;

    assertThatThrownBy(() -> submit(null))
        .isInstanceOfSatisfying(
            ApplicationDeniedException.class,
            e ->
                assertThat(e.reason())
                    .isEqualTo(ApplicationDeniedException.Reason.ALREADY_APPLIED));
    assertNothingWritten("already_applied");
  }

  // Regla 4: si otro envío gana la carrera después de la lectura, el índice lo detiene igual.
  @Test
  void losingTheRaceAtTheIndexIsAlsoAlreadyApplied() {
    store.loseTheRace = true;

    assertThatThrownBy(() -> submit(null)).isInstanceOf(ApplicationDeniedException.class);
    assertThat(snapshots).isEmpty();
    assertThat(events).isEmpty();
    assertThat(metrics).containsExactly("already_applied");
  }

  // Regla 3: si la copia falla, el caso de uso no sigue; la transacción deshace lo escrito.
  @Test
  void aFailedSnapshotStopsBeforeTheEventAndTheStoredResponse() {
    snapshotFailure = new InvalidStateException();

    assertThatThrownBy(() -> submit("clave-1")).isSameAs(snapshotFailure);
    assertThat(events).isEmpty();
    assertThat(keys.responses).isEmpty();
  }

  @Test
  void repeatingTheSameKeyReturnsTheSameApplicationWithoutDoingItAgain() {
    SubmittedApplication first = submit("clave-1");

    SubmittedApplication again = submit("clave-1");

    assertThat(again).isEqualTo(first);
    assertThat(store.rows).hasSize(1);
    assertThat(snapshots).hasSize(1);
    assertThat(events).hasSize(1);
    assertThat(metrics).containsExactly("submitted", "replayed");
  }

  @Test
  void theSameKeyForAnotherPostingIsRejected() {
    submit("clave-1");

    SubmitApplicationCommand other =
        new SubmitApplicationCommand(candidate, UUID.randomUUID(), "clave-1");
    assertThatThrownBy(() -> service.execute(other))
        .isInstanceOf(IdempotencyKeyReusedException.class);
  }

  @Test
  void aMalformedKeyIsAValidationError() {
    assertThatThrownBy(() -> new SubmitApplicationCommand(candidate, job, "con espacio"))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> new SubmitApplicationCommand(candidate, job, ""))
        .isInstanceOf(ValidationFailedException.class);
    String tooLong = "k".repeat(256);
    assertThatThrownBy(() -> new SubmitApplicationCommand(candidate, job, tooLong))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(new SubmitApplicationCommand(candidate, job, "k".repeat(255)).idempotencyKey())
        .hasSize(255);
  }

  private void assertNothingWritten(String outcome) {
    assertThat(store.rows).isEmpty();
    assertThat(store.history).isEmpty();
    assertThat(snapshots).isEmpty();
    assertThat(events).isEmpty();
    assertThat(metrics).containsExactly(outcome);
  }

  private static final class Store implements ApplicationStorePort {
    final Map<UUID, Application> rows = new HashMap<>();
    final List<StatusChange> history = new ArrayList<>();
    boolean open;
    boolean loseTheRace;

    @Override
    public boolean insertIfNoneOpen(Application application, StatusChange change) {
      if (loseTheRace) {
        return false;
      }
      rows.put(application.id().value(), application);
      history.add(change);
      return true;
    }

    @Override
    public boolean hasOpenApplication(UUID candidateProfileId, UUID jobPostingId) {
      return open;
    }

    @Override
    public Optional<Application> findById(ApplicationId id) {
      return Optional.ofNullable(rows.get(id.value()));
    }

    @Override
    public boolean updateIfVersion(
        Application application, StatusChange change, long expectedVersion) {
      throw new UnsupportedOperationException("postular no modifica postulaciones");
    }

    @Override
    public List<Application> findByCandidate(AccountId candidate, int limit, int offset) {
      throw new UnsupportedOperationException();
    }

    @Override
    public long countByCandidate(AccountId candidate) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Application> findByCandidateAndJobs(
        AccountId candidate, java.util.Collection<UUID> jobPostingIds) {
      return List.of();
    }

    @Override
    public List<Application> findByJob(UUID jobPostingId, int limit) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Map<ApplicationId, List<StatusChange>> historyOf(
        java.util.Collection<ApplicationId> ids) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class Keys implements IdempotencyKeysPort {
    final Map<String, String> claimed = new HashMap<>();
    final Map<String, String> responses = new HashMap<>();

    @Override
    public Optional<String> claim(AccountId account, String key, String requestHash) {
      String earlier = claimed.putIfAbsent(account + key, requestHash);
      if (earlier == null) {
        return Optional.empty();
      }
      if (!earlier.equals(requestHash)) {
        throw new IdempotencyKeyReusedException();
      }
      return Optional.of(responses.get(account + key));
    }

    @Override
    public void complete(AccountId account, String key, String response) {
      responses.put(account + key, response);
    }
  }

  // ---- formulario de postulación (TDD de ats y tracker §10.6) ----

  // Un cuerpo vacío en una vacante sin preguntas sigue siendo un clic.
  @Test
  void aBodyWithoutFingerprintIsAOneClickApplication() {
    assertThat(submitForm(null, Map.of()).applicationId()).isNotNull();
  }

  private static final FormQuestion MODALITY =
      new FormQuestion(
          0,
          QuestionType.SINGLE_CHOICE,
          "¿Qué modalidad prefieres?",
          true,
          List.of("REMOTE", "HYBRID", "ONSITE"),
          "DESIRED_MODALITY",
          null,
          List.of("REMOTE"));
  private static final FormQuestion WHY =
      new FormQuestion(1, QuestionType.TEXT, "¿Por qué?", true, List.of(), null, null, List.of());
  private static final FormQuestion PORTFOLIO =
      new FormQuestion(
          2, QuestionType.TEXT, "Tu portafolio", false, List.of(), null, null, List.of());

  private SubmittedApplication submitForm(
      String fingerprint, Map<Integer, SubmittedForm.Answer> given) {
    return service.execute(
        new SubmitApplicationCommand(candidate, job, null, new SubmittedForm(fingerprint, given)));
  }

  // BR-APPQ-05 a 07: el origen lo decide el servidor; una opcional vacía también se guarda.
  @Test
  void theAnswersAreStoredWithTheQuestionAndAnOriginTheServerDecides() {
    form = new ApplicationFormPort.Form("h1", List.of(MODALITY, WHY, PORTFOLIO));

    SubmittedApplication sent =
        submitForm(
            "h1",
            Map.of(
                0,
                new SubmittedForm.Answer(List.of("REMOTE"), true),
                1,
                new SubmittedForm.Answer(List.of("  Me gusta el producto "), false)));

    List<ApplicationAnswer> stored =
        answers.findByApplication(new ApplicationId(sent.applicationId()));
    assertThat(stored)
        .extracting(ApplicationAnswer::source)
        .containsExactly(
            AnswerSource.AUTO_FILLED_FROM_PROFILE,
            AnswerSource.CANDIDATE_PROVIDED,
            AnswerSource.CANDIDATE_PROVIDED);
    assertThat(stored.get(1).value()).containsExactly("Me gusta el producto");
    assertThat(stored.get(2).value()).isEmpty();
    assertThat(stored.get(0).question().prompt()).isEqualTo("¿Qué modalidad prefieres?");
    // BR-APPQ-08: las respuestas no cambian el evento ni deciden nada.
    assertThat(events)
        .extracting(OutboxEvent::eventType)
        .containsExactly(ApplicationEvents.SUBMITTED);
  }

  // Editar lo prellenado lo vuelve respuesta del candidato, que no necesita confirmación.
  @Test
  void anEditedPrefilledAnswerIsTheCandidatesOwn() {
    form = new ApplicationFormPort.Form("h1", List.of(MODALITY));

    SubmittedApplication sent =
        submitForm("h1", Map.of(0, new SubmittedForm.Answer(List.of("ONSITE"), false)));

    assertThat(answers.findByApplication(new ApplicationId(sent.applicationId())))
        .extracting(ApplicationAnswer::source)
        .containsExactly(AnswerSource.CANDIDATE_PROVIDED);
  }

  // BR-APPQ-02 y 06: todos los errores juntos, por posición, y nada guardado.
  @Test
  void anUnconfirmedPrefilledAnswerAndAMissingRequiredOneAreRejectedTogether() {
    form = new ApplicationFormPort.Form("h1", List.of(MODALITY, WHY));

    assertThatThrownBy(
            () -> submitForm("h1", Map.of(0, new SubmittedForm.Answer(List.of("REMOTE"), false))))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .containsExactly("answers[0]:NOT_CONFIRMED", "answers[1]:REQUIRED"));
    assertThat(store.rows).isEmpty();
    assertThat(answers.byApplication).isEmpty();
    assertThat(metrics).contains("invalid_answers");
  }

  private static final FormQuestion LETTER =
      new FormQuestion(
          0, QuestionType.FILE_UPLOAD, "Adjunta tu carta", true, List.of(), null, null, List.of());

  private AnswerFile uploaded(AccountId owner) {
    return files.put(
        new AnswerFile(
            UUID.randomUUID(),
            owner,
            "answer/" + UUID.randomUUID(),
            "carta.pdf",
            FileType.PDF,
            1024,
            "a".repeat(64),
            NOW,
            null,
            false));
  }

  // BR-APPQ-01: el valor es el identificador del archivo; al enviar queda de esa postulación.
  @Test
  void aFileAnswerBindsTheCandidatesUploadToTheApplication() {
    form = new ApplicationFormPort.Form("h1", List.of(LETTER));
    AnswerFile letter = uploaded(candidate);

    SubmittedApplication sent =
        submitForm(
            "h1",
            Map.of(
                0, new SubmittedForm.Answer(List.of(letter.id().toString().toUpperCase()), false)));

    assertThat(files.rows.get(letter.id()).application())
        .isEqualTo(new ApplicationId(sent.applicationId()));
    assertThat(answers.findByApplication(new ApplicationId(sent.applicationId())))
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.value()).containsExactly(letter.id().toString());
              assertThat(a.source()).isEqualTo(AnswerSource.CANDIDATE_PROVIDED);
            });
  }

  // Un identificador de otra cuenta, uno ya usado o uno inventado no sirven, y nada se guarda.
  @Test
  void aFileThatIsNotTheCandidatesOrIsAlreadyUsedIsRejected() {
    form = new ApplicationFormPort.Form("h1", List.of(LETTER));
    AnswerFile someoneElses = uploaded(new AccountId(UUID.randomUUID()));
    AnswerFile mine = uploaded(candidate);
    submitForm("h1", Map.of(0, new SubmittedForm.Answer(List.of(mine.id().toString()), false)));
    store.rows.clear();
    store.history.clear();
    keys.claimed.clear();

    for (UUID id : List.of(someoneElses.id(), mine.id(), UUID.randomUUID())) {
      assertThatThrownBy(
              () ->
                  submitForm(
                      "h1", Map.of(0, new SubmittedForm.Answer(List.of(id.toString()), false))))
          .isInstanceOfSatisfying(
              ValidationFailedException.class,
              e ->
                  assertThat(e.violations())
                      .extracting(v -> v.field() + ":" + v.code())
                      .containsExactly("answers[0]:INVALID_VALUE"));
    }
    var notAnId = Map.of(0, new SubmittedForm.Answer(List.of("no-es-un-id"), false));
    assertThatThrownBy(() -> submitForm("h1", notAnId))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(store.rows).isEmpty();
    assertThat(files.rows.get(someoneElses.id()).attached()).isFalse();
  }

  // Si entre comprobar y vincular otra respuesta usó el archivo, la sentencia condicional lo
  // detecta y el envío falla entero (la transacción real deshace lo escrito).
  @Test
  void aFileUsedByAnotherAnswerInTheMeantimeFailsTheSubmission() {
    form = new ApplicationFormPort.Form("h1", List.of(LETTER));
    AnswerFile letter = uploaded(candidate);
    files.loseTheRace = true;

    assertThatThrownBy(
            () ->
                submitForm(
                    "h1",
                    Map.of(0, new SubmittedForm.Answer(List.of(letter.id().toString()), false))))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.code())
                    .containsExactly("INVALID_VALUE"));
  }

  // BR-APPQ-13: si el formulario cambió desde que se leyó, no se guarda nada.
  @Test
  void aChangedFormIsRejectedWithoutSavingAnything() {
    form = new ApplicationFormPort.Form("h2", List.of(WHY));

    var answered = Map.of(1, new SubmittedForm.Answer(List.of("x"), false));
    Map<Integer, SubmittedForm.Answer> none = Map.of();
    assertThatThrownBy(() -> submitForm("h1", answered)).isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> submit(null)).isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> submitForm(null, none)).isInstanceOf(StaleStateException.class);
    assertThat(store.rows).isEmpty();
    assertThat(metrics).contains("stale_form");
  }

  @Test
  void anAnswerToAQuestionThatDoesNotExistIsRejected() {
    form = new ApplicationFormPort.Form("h1", List.of(PORTFOLIO));

    assertThatThrownBy(
            () -> submitForm("h1", Map.of(5, new SubmittedForm.Answer(List.of("x"), false))))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field() + ":" + v.code())
                    .containsExactly("answers:OUT_OF_RANGE"));
  }
}
