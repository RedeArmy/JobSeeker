package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationCvPort;
import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationService;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvQuery;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvService;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationService;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.ats.domain.model.StatusChange;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Los movimientos del reclutador (sub-paso 5 del TDD de `ats`): cambiar de etapa, decidir, reabrir
 * y descargar el CV, sobre el flujo común de autorización y versión.
 */
class RecruiterMovesTest {

  private static final Instant APPLIED = Instant.parse("2026-11-27T10:00:00Z");
  private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryApplications store = new InMemoryApplications();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final List<ApplicationId> stageSnapshots = new ArrayList<>();
  private boolean isRecruiter = true;
  private String jobStatus = "PUBLISHED";
  private ApplicationCvPort.Download download =
      new ApplicationCvPort.Signed(URI.create("https://almacen.example/firmada"));
  private final List<UUID> presigned = new ArrayList<>();

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return isRecruiter;
        }
      };

  private final RecruiterMoves moves =
      new RecruiterMoves(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of(jobStatus)
                  : Optional.empty(),
          store,
          new RecruiterMoves.Records(events::add, entry -> {}),
          (u, o) -> metrics.add(o),
          UUID::randomUUID,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final com.usac.jobseeker.ats.application.support.InMemorySubstages substages =
      new com.usac.jobseeker.ats.application.support.InMemorySubstages();

  private final ChangeApplicationStageService stage =
      new ChangeApplicationStageService(
          moves,
          new ApplicationSnapshotPort() {
            @Override
            public void snapshotOnSubmit(AccountId a, UUID j, ApplicationId id) {
              throw new UnsupportedOperationException();
            }

            @Override
            public void snapshotOnStageChange(AccountId a, UUID j, ApplicationId id) {
              stageSnapshots.add(id);
            }
          },
          substages,
          Clock.fixed(NOW, ZoneOffset.UTC));
  private final DecideApplicationService decide = new DecideApplicationService(moves);
  private final ReopenApplicationService reopen = new ReopenApplicationService(moves);
  private final GetApplicationCvService cv =
      new GetApplicationCvService(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of(jobStatus)
                  : Optional.empty(),
          store,
          (profile, file) -> {
            presigned.add(file);
            return download;
          },
          (u, o) -> metrics.add(o),
          entry -> {});

  private Application applied() {
    return store.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            new AccountId(UUID.randomUUID()),
            job,
            UUID.randomUUID(),
            UUID.randomUUID(),
            APPLIED));
  }

  private Application rejected(PipelineStage at) {
    Application active = applied();
    if (at != PipelineStage.NEW) {
      active =
          store.put(active.changeStage(at, ChangeInitiator.RECRUITER, UUID.randomUUID(), APPLIED));
    }
    return store.put(
        active.reject(
            RejectionReason.CANDIDATE_UNRESPONSIVE,
            ChangeInitiator.RECRUITER,
            UUID.randomUUID(),
            APPLIED));
  }

  private MovedApplication moveTo(Application a, PipelineStage to, long version) {
    return stage.execute(new ChangeApplicationStageCommand(recruiter, a.id().value(), to, version));
  }

  private List<StatusChange> historyOf(Application a) {
    return store.historyOf(List.of(a.id())).get(a.id());
  }

  // ---- estados internos (REQ-R-01, BR-TRACK-03) ----

  private ChangeApplicationStageCommand moveWithin(
      Application a, PipelineStage to, long version, UUID substage) {
    return new ChangeApplicationStageCommand(recruiter, a.id().value(), to, version, substage);
  }

  @Test
  void movingWithAnInternalStateLabelsTheApplicationAndMovingWithoutOneClearsTheOldLabel() {
    Application a = applied();
    UUID screening = substages.put(job, PipelineStage.REVIEW, "Filtro telefónico").id();

    stage.execute(moveWithin(a, PipelineStage.REVIEW, 1, screening));
    assertThat(substages.substageOf(a.id().value())).contains(screening);

    stage.execute(moveWithin(a, PipelineStage.INTERVIEW, 2, null));
    assertThat(substages.substageOf(a.id().value()))
        .as("la etiqueta era de otra columna")
        .isEmpty();
  }

  // El candidato no ve las etiquetas, así que cambiarlas no es un movimiento: ni versión, ni
  // historial, ni evento, ni foto del puntaje.
  @Test
  void relabelingInTheSameColumnChangesNothingTheCandidateCouldSee() {
    Application a = applied();
    UUID first = substages.put(job, PipelineStage.NEW, "Sin revisar").id();
    UUID second = substages.put(job, PipelineStage.NEW, "Revisada").id();
    stage.execute(moveWithin(a, PipelineStage.NEW, 1, first));
    int history = historyOf(a).size();

    MovedApplication result = stage.execute(moveWithin(a, PipelineStage.NEW, 1, second));

    assertThat(substages.substageOf(a.id().value())).contains(second);
    assertThat(result.version()).isEqualTo(1);
    assertThat(historyOf(a)).hasSize(history);
    assertThat(events).isEmpty();
    assertThat(stageSnapshots).isEmpty();
    assertThat(metrics).endsWith("relabeled");
  }

  @Test
  void theSameColumnWithoutAnInternalStateOrOnAFinishedApplicationIsNotAMove() {
    Application a = applied();
    UUID label = substages.put(job, PipelineStage.NEW, "Sin revisar").id();

    var withoutState = moveWithin(a, PipelineStage.NEW, 1, null);
    assertThatThrownBy(() -> stage.execute(withoutState))
        .isInstanceOf(InvalidTransitionException.class);
    Application rejected = rejected(PipelineStage.NEW);
    var onFinished = moveWithin(rejected, PipelineStage.NEW, rejected.version(), label);
    assertThatThrownBy(() -> stage.execute(onFinished))
        .isInstanceOf(InvalidTransitionException.class);
    assertThat(substages.assignments).isEmpty();
  }

  @Test
  void anInternalStateOfAnotherColumnJobOrNobodyIsRejectedBeforeAnythingMoves() {
    Application a = applied();
    UUID otherColumn = substages.put(job, PipelineStage.OFFER, "Oferta enviada").id();
    UUID otherJob = substages.put(UUID.randomUUID(), PipelineStage.REVIEW, "Ajena").id();

    for (UUID wrong : new UUID[] {otherColumn, otherJob, UUID.randomUUID()}) {
      var withWrongState = moveWithin(a, PipelineStage.REVIEW, 1, wrong);
      assertThatThrownBy(() -> stage.execute(withWrongState))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(store.rows.get(a.id()).stage()).isEqualTo(PipelineStage.NEW);
    assertThat(events).isEmpty();
    assertThat(substages.assignments).isEmpty();
  }

  // ---- cambiar de etapa ----

  @Test
  void movingWritesTheHistoryTheEventAndTheStageSnapshot() {
    Application a = applied();

    MovedApplication moved = moveTo(a, PipelineStage.INTERVIEW, 1);

    assertThat(moved.stage()).isEqualTo("INTERVIEW");
    assertThat(moved.version()).isEqualTo(2);
    assertThat(moved.updatedAt()).isEqualTo(NOW);
    assertThat(historyOf(a))
        .last()
        .satisfies(
            c -> {
              assertThat(c.fromStage()).isEqualTo(PipelineStage.NEW);
              assertThat(c.toStage()).isEqualTo(PipelineStage.INTERVIEW);
              assertThat(c.initiator()).isEqualTo(ChangeInitiator.RECRUITER);
            });
    assertThat(events)
        .singleElement()
        .satisfies(e -> assertThat(e.eventType()).isEqualTo(ApplicationEvents.STATUS_CHANGED));
    assertThat(stageSnapshots).as("TD-040").containsExactly(a.id());
    assertThat(metrics).containsExactly("moved");
  }

  @Test
  void anOldVersionIsStaleAndWritesNothing() {
    Application a = applied();

    assertThatThrownBy(() -> moveTo(a, PipelineStage.REVIEW, 7))
        .isInstanceOf(StaleStateException.class);
    assertThat(store.findById(a.id())).contains(a);
    assertThat(events).isEmpty();
    assertThat(stageSnapshots).isEmpty();
    assertThat(metrics).containsExactly("stale");
  }

  @Test
  void losingTheRaceAtTheDatabaseIsAlsoStale() {
    Application a = applied();
    store.loseTheRace = true;

    assertThatThrownBy(() -> moveTo(a, PipelineStage.REVIEW, 1))
        .isInstanceOf(StaleStateException.class);
    assertThat(events).isEmpty();
  }

  @Test
  void theSameColumnOrAFinishedApplicationIsAnInvalidTransition() {
    Application a = applied();
    Application finished = rejected(PipelineStage.NEW);
    long finishedVersion = finished.version();

    assertThatThrownBy(() -> moveTo(a, PipelineStage.NEW, 1))
        .isInstanceOf(InvalidTransitionException.class);
    assertThatThrownBy(() -> moveTo(finished, PipelineStage.OFFER, finishedVersion))
        .isInstanceOf(InvalidTransitionException.class);
    assertThat(metrics).containsExactly("invalid_transition", "invalid_transition");
  }

  // Regla 1: la postulación de una vacante ajena no existe; tampoco una que no existe.
  @Test
  void aForeignOrUnknownApplicationDoesNotExistAndAnyoneElseIsForbidden() {
    Application a = applied();
    var foreign =
        new ChangeApplicationStageCommand(
            new AccountId(UUID.randomUUID()), a.id().value(), PipelineStage.REVIEW, 1);
    var unknown =
        new ChangeApplicationStageCommand(recruiter, UUID.randomUUID(), PipelineStage.REVIEW, 1);

    assertThatThrownBy(() -> stage.execute(foreign)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> stage.execute(unknown)).isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(() -> moveTo(a, PipelineStage.REVIEW, 1))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  // ---- decidir ----

  @Test
  void rejectingStoresTheReasonAndHiringFinishes() {
    Application toReject = applied();
    Application toHire = applied();

    MovedApplication rejected =
        decide.execute(
            new DecideApplicationCommand(
                recruiter,
                toReject.id().value(),
                DecideApplicationCommand.Decision.REJECTED,
                RejectionReason.NOT_A_FIT,
                1));
    MovedApplication hired =
        decide.execute(
            new DecideApplicationCommand(
                recruiter, toHire.id().value(), DecideApplicationCommand.Decision.HIRED, null, 1));

    assertThat(rejected.status()).isEqualTo("REJECTED");
    assertThat(rejected.rejectionReason()).isEqualTo("NOT_A_FIT");
    assertThat(historyOf(toReject))
        .last()
        .satisfies(c -> assertThat(c.rejectionReason()).isEqualTo(RejectionReason.NOT_A_FIT));
    assertThat(hired.status()).isEqualTo("HIRED");
    assertThat(metrics).containsExactly("rejected", "hired");
  }

  // D5: un descarte sin motivo no se puede auditar después; una contratación no lleva motivo.
  @Test
  void aRejectionNeedsAReasonAndAHireCannotHaveOne() {
    Application a = applied();
    var noReason =
        new DecideApplicationCommand(
            recruiter, a.id().value(), DecideApplicationCommand.Decision.REJECTED, null, 1);
    UUID id = a.id().value();

    assertThatThrownBy(() -> decide.execute(noReason))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                new DecideApplicationCommand(
                    recruiter,
                    id,
                    DecideApplicationCommand.Decision.HIRED,
                    RejectionReason.OTHER,
                    1))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(store.findById(a.id()).orElseThrow().status()).isEqualTo(ApplicationStatus.ACTIVE);
  }

  // ---- reabrir (D3) ----

  @Test
  void reopeningReturnsToTheColumnItHadAndClearsTheReason() {
    Application r = rejected(PipelineStage.OFFER);

    MovedApplication reopened =
        reopen.execute(new ReopenApplicationCommand(recruiter, r.id().value(), r.version()));

    assertThat(reopened.status()).isEqualTo("ACTIVE");
    assertThat(reopened.stage()).isEqualTo("OFFER");
    assertThat(reopened.rejectionReason()).isNull();
    assertThat(historyOf(r))
        .extracting(StatusChange::rejectionReason)
        .contains(RejectionReason.CANDIDATE_UNRESPONSIVE);
    assertThat(metrics).containsExactly("reopened");
  }

  // BR-TRACK-04: con la vacante archivada, el proceso ya no se reabre.
  @Test
  void anArchivedPostingCannotReopenAndAnActiveApplicationIsNotRejected() {
    Application r = rejected(PipelineStage.NEW);
    Application active = applied();
    var onArchived = new ReopenApplicationCommand(recruiter, r.id().value(), r.version());
    var notRejected = new ReopenApplicationCommand(recruiter, active.id().value(), 1);

    jobStatus = "ARCHIVED";
    assertThatThrownBy(() -> reopen.execute(onArchived)).isInstanceOf(InvalidStateException.class);
    jobStatus = "CLOSED";
    assertThatThrownBy(() -> reopen.execute(notRejected))
        .isInstanceOf(InvalidTransitionException.class);
    assertThat(reopen.execute(onArchived).status()).as("cerrada sí").isEqualTo("ACTIVE");
  }

  // ---- el CV con que se postuló ----

  @Test
  void theCvIsSignedForTheOwnerOnlyAndAnAnonymizedOneIsGone() {
    Application a = applied();
    GetApplicationCvQuery mine = new GetApplicationCvQuery(recruiter, a.id().value());
    GetApplicationCvQuery foreign =
        new GetApplicationCvQuery(new AccountId(UUID.randomUUID()), a.id().value());

    assertThat(cv.execute(mine)).isEqualTo(URI.create("https://almacen.example/firmada"));
    assertThat(presigned).containsExactly(a.cvFileId());
    assertThatThrownBy(() -> cv.execute(foreign)).isInstanceOf(NotFoundException.class);
    assertThat(presigned).as("nunca se firma para otro").hasSize(1);

    download = new ApplicationCvPort.Gone();
    assertThatThrownBy(() -> cv.execute(mine)).isInstanceOf(GoneException.class);
    download = new ApplicationCvPort.Missing();
    assertThatThrownBy(() -> cv.execute(mine)).isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(() -> cv.execute(mine)).isInstanceOf(ForbiddenCapabilityException.class);
  }
}
