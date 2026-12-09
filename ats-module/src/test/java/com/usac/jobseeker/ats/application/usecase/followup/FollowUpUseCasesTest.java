package com.usac.jobseeker.ats.application.usecase.followup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpService;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersCommand;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersService;
import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsService;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpService;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Pedir, responder, leer y borrar respuestas de solicitudes de información (BR-FUP-01 a 05). */
class FollowUpUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final AccountId stranger = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryApplications applications = new InMemoryApplications();
  private final Store store = new Store();
  private final com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles files =
      new com.usac.jobseeker.ats.application.usecase.InMemoryAnswerFiles();
  private final List<String> notices = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return true;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return !accountId.equals(candidate);
        }
      };

  private final RequestFollowUpService request =
      new RequestFollowUpService(
          capabilities,
          (who, posting) ->
              who.equals(recruiter) && posting.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          applications,
          new RequestFollowUpService.Writes(
              store, (who, type) -> notices.add(type + ":" + who.value()), audit::add),
          (useCase, outcome) -> metrics.add(outcome),
          CLOCK,
          UUID::randomUUID);

  private final AnswerFollowUpService answer =
      new AnswerFollowUpService(
          store,
          files,
          applications,
          (who, type) -> notices.add(type + ":" + who.value()),
          (useCase, outcome) -> metrics.add(outcome),
          CLOCK);

  private final ListFollowUpsService list =
      new ListFollowUpsService(
          capabilities,
          (who, posting) ->
              who.equals(recruiter) && posting.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          applications,
          store,
          files,
          (useCase, outcome) -> metrics.add(outcome));

  private Application applied() {
    return applications.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            candidate,
            job,
            UUID.randomUUID(),
            UUID.randomUUID(),
            NOW));
  }

  private UUID ask(AccountId who, Application application) {
    return request.execute(
        new RequestFollowUpCommand(
            who,
            application.id().value(),
            List.of(
                new FollowUpRequest.ItemDraft("¿Disponible?", QuestionType.YES_NO, true, null))));
  }

  @Test
  void theRecruiterAsksTheCandidateIsNotifiedAndTheApplicationIsUntouched() {
    Application application = applied();
    long version = application.version();

    UUID id = ask(recruiter, application);

    assertThat(store.rows.get(id).status()).isEqualTo(FollowUpRequest.Status.PENDING);
    assertThat(notices).containsExactly("FOLLOW_UP_REQUEST:" + candidate.value());
    assertThat(audit)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.action()).isEqualTo("FOLLOW_UP_REQUESTED");
              assertThat(e.details()).containsEntry("items", "1");
            });
    // BR-FUP-05: pedir no mueve la postulación.
    assertThat(applications.rows.get(application.id()).version()).isEqualTo(version);
  }

  @Test
  void onlyTheOwnerOfTheJobAsksAndOnlyOnAnApplicationInProgressWithAtMostThreePending() {
    Application application = applied();
    assertThatThrownBy(() -> ask(candidate, application))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> ask(stranger, application)).isInstanceOf(NotFoundException.class);

    ask(recruiter, application);
    ask(recruiter, application);
    ask(recruiter, application);
    assertThatThrownBy(() -> ask(recruiter, application))
        .isInstanceOf(ValidationFailedException.class);

    Application finished =
        applications.put(applied().withdraw(ChangeInitiator.CANDIDATE, UUID.randomUUID(), NOW));
    assertThatThrownBy(() -> ask(recruiter, finished)).isInstanceOf(InvalidStateException.class);
    assertThat(metrics).contains("forbidden", "not_found", "too_many", "invalid_state");
  }

  @Test
  void theCandidateAnswersOnceAndTheRecruiterIsNotified() {
    Application application = applied();
    UUID id = ask(recruiter, application);
    notices.clear();

    answer.execute(new AnswerFollowUpCommand(candidate, id, Map.of(0, List.of("true"))));

    assertThat(store.rows.get(id).status()).isEqualTo(FollowUpRequest.Status.ANSWERED);
    assertThat(notices).containsExactly("FOLLOW_UP_ANSWERED:" + recruiter.value());
    var command = new AnswerFollowUpCommand(candidate, id, Map.of(0, List.of("false")));
    assertThatThrownBy(() -> answer.execute(command)).isInstanceOf(InvalidStateException.class);
  }

  // BR-APPQ-01: la respuesta de archivo es el identificador de lo que subió el candidato; queda
  // vinculada a la postulación y solo el candidato puede usar su propio archivo.
  @Test
  void aFileAnswerBindsTheUploadAndIsShownWithItsNameButNeverItsKey() {
    Application application = applied();
    UUID id =
        request.execute(
            new RequestFollowUpCommand(
                recruiter,
                application.id().value(),
                List.of(
                    new FollowUpRequest.ItemDraft(
                        "Adjunta tu certificado", QuestionType.FILE_UPLOAD, true, null))));
    AnswerFile mine = file(candidate);
    AnswerFile theirs = file(stranger);
    var wrong =
        new AnswerFollowUpCommand(candidate, id, Map.of(0, List.of(theirs.id().toString())));
    assertThatThrownBy(() -> answer.execute(wrong)).isInstanceOf(ValidationFailedException.class);
    assertThat(store.rows.get(id).status()).isEqualTo(FollowUpRequest.Status.PENDING);

    answer.execute(
        new AnswerFollowUpCommand(candidate, id, Map.of(0, List.of(mine.id().toString()))));

    assertThat(files.rows.get(mine.id()).application()).isEqualTo(application.id());
    FollowUpView.Item shown =
        list.execute(new ListFollowUpsQuery(recruiter, application.id().value()))
            .get(0)
            .items()
            .get(0);
    assertThat(shown.answer()).containsExactly(mine.id().toString());
    assertThat(shown.file().name()).isEqualTo("certificado.pdf");
    assertThat(shown.file().erased()).isFalse();
  }

  private AnswerFile file(AccountId owner) {
    return files.put(
        new AnswerFile(
            UUID.randomUUID(),
            owner,
            "answer/" + UUID.randomUUID(),
            "certificado.pdf",
            FileType.PDF,
            2048,
            "b".repeat(64),
            NOW,
            null,
            false));
  }

  @Test
  void nobodyButTheCandidateAnswersAndALostRaceIsAlreadyAnswered() {
    Application application = applied();
    UUID id = ask(recruiter, application);
    var command = new AnswerFollowUpCommand(recruiter, id, Map.of(0, List.of("true")));
    assertThatThrownBy(() -> answer.execute(command)).isInstanceOf(NotFoundException.class);

    store.loseTheRace = true;
    var command2 = new AnswerFollowUpCommand(candidate, id, Map.of(0, List.of("true")));
    assertThatThrownBy(() -> answer.execute(command2)).isInstanceOf(InvalidStateException.class);
    assertThat(notices).hasSize(1);
  }

  @Test
  void theCandidateAndTheOwnerReadThemAndNobodyElse() {
    Application application = applied();
    ask(recruiter, application);

    List<FollowUpView> seen =
        list.execute(new ListFollowUpsQuery(candidate, application.id().value()));
    assertThat(seen)
        .singleElement()
        .satisfies(
            v -> {
              assertThat(v.status()).isEqualTo("PENDING");
              assertThat(v.items())
                  .singleElement()
                  .satisfies(i -> assertThat(i.type()).isEqualTo("YES_NO"));
            });
    assertThat(list.execute(new ListFollowUpsQuery(recruiter, application.id().value())))
        .hasSize(1);
    var query = new ListFollowUpsQuery(stranger, application.id().value());
    assertThatThrownBy(() -> list.execute(query)).isInstanceOf(NotFoundException.class);
    assertThat(metrics).contains("found", "not_found");
  }

  @Test
  void erasingAnswersIsLeftToTheStore() {
    new EraseFollowUpAnswersService(store, (useCase, outcome) -> metrics.add(outcome))
        .execute(new EraseFollowUpAnswersCommand(candidate));

    assertThat(store.erased).containsExactly(candidate);
  }

  /** Almacén en memoria con la misma regla de carrera que el adaptador JDBC. */
  private static final class Store implements FollowUpStorePort {

    final Map<UUID, FollowUpRequest> rows = new LinkedHashMap<>();
    final List<AccountId> erased = new ArrayList<>();
    boolean loseTheRace;

    @Override
    public void insert(FollowUpRequest request) {
      rows.put(request.id(), request);
    }

    @Override
    public Optional<FollowUpRequest> findById(UUID id) {
      return Optional.ofNullable(rows.get(id));
    }

    @Override
    public boolean saveAnswersIfPending(FollowUpRequest answered) {
      if (loseTheRace || rows.get(answered.id()).status() != FollowUpRequest.Status.PENDING) {
        return false;
      }
      rows.put(answered.id(), answered);
      return true;
    }

    @Override
    public List<FollowUpRequest> findByApplication(ApplicationId application) {
      return rows.values().stream().filter(r -> r.application().equals(application)).toList();
    }

    @Override
    public long countPending(ApplicationId application) {
      return findByApplication(application).stream()
          .filter(r -> r.status() == FollowUpRequest.Status.PENDING)
          .count();
    }

    @Override
    public int eraseAnswersOf(AccountId candidate) {
      erased.add(candidate);
      return 0;
    }
  }
}
