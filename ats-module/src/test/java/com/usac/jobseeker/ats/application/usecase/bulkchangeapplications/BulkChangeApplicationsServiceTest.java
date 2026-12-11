package com.usac.jobseeker.ats.application.usecase.bulkchangeapplications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand.Action;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand.Item;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase.Outcome;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase.Result;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** REQ-R-05: acciones en lote con el resultado de cada postulación y un tope de 50. */
class BulkChangeApplicationsServiceTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryApplications store = new InMemoryApplications();
  private final List<Object> sent = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private boolean isRecruiter = true;
  private boolean flagOn = true;
  private Function<UUID, RuntimeException> failure = id -> null;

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

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagOn && FeatureFlags.BULK_APPLICATION_ACTIONS.equals(flag);
        }
      };

  private MovedApplication run(UUID application, Object command) {
    sent.add(command);
    RuntimeException error = failure.apply(application);
    if (error != null) {
      throw error;
    }
    return new MovedApplication(application, "ACTIVE", "REVIEW", null, 2, Instant.EPOCH);
  }

  private final BulkChangeApplicationsService bulk =
      new BulkChangeApplicationsService(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          store,
          flags,
          new BulkChangeApplicationsService.Moves(
              command -> run(command.applicationId(), command),
              command -> run(command.applicationId(), command)),
          (u, o) -> metrics.add(o));

  private UUID applied(UUID inJob) {
    return store
        .put(
            Application.submit(
                new ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                new AccountId(UUID.randomUUID()),
                inJob,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.EPOCH))
        .id()
        .value();
  }

  private List<Outcome> move(List<Item> items) {
    return bulk.execute(
        new BulkChangeApplicationsCommand(
            recruiter, job, new Action.Move(PipelineStage.REVIEW), items));
  }

  @Test
  void eachApplicationRunsAsIfItWereAloneAndTheAnswerIsPerApplication() {
    UUID a = applied(job);
    UUID b = applied(job);

    List<Outcome> outcomes = move(List.of(new Item(a, 1), new Item(b, 1)));

    assertThat(outcomes).extracting(Outcome::result).containsExactly(Result.OK, Result.OK);
    assertThat(sent)
        .containsExactly(
            new ChangeApplicationStageCommand(recruiter, a, PipelineStage.REVIEW, 1),
            new ChangeApplicationStageCommand(recruiter, b, PipelineStage.REVIEW, 1));
    assertThat(metrics).containsExactly("ok");
  }

  @Test
  void aFailureDoesNotStopTheOthersAndEachErrorHasItsOwnResult() {
    UUID stale = applied(job);
    UUID invalid = applied(job);
    UUID blocked = applied(job);
    UUID gone = applied(job);
    UUID bad = applied(job);
    UUID fine = applied(job);
    failure =
        id ->
            id.equals(stale)
                ? new StaleStateException()
                : id.equals(invalid)
                    ? new InvalidTransitionException()
                    : id.equals(blocked)
                        ? new InvalidStateException()
                        : id.equals(gone)
                            ? new NotFoundException()
                            : id.equals(bad)
                                ? new ValidationFailedException(
                                    List.of(
                                        new com.usac.jobseeker.common.domain.error.FieldViolation(
                                            "x", "INVALID")))
                                : null;

    List<Outcome> outcomes =
        move(
            List.of(
                new Item(stale, 1),
                new Item(invalid, 1),
                new Item(blocked, 1),
                new Item(gone, 1),
                new Item(bad, 1),
                new Item(fine, 1)));

    assertThat(outcomes)
        .extracting(Outcome::result)
        .containsExactly(
            Result.STALE_STATE,
            Result.INVALID_TRANSITION,
            Result.INVALID_STATE,
            Result.NOT_FOUND,
            Result.INVALID,
            Result.OK);
    assertThat(sent).hasSize(6);
  }

  @Test
  void rejectingSendsTheDecisionWithTheReasonAndAnApplicationOfAnotherJobIsNotFound() {
    UUID own = applied(job);
    UUID foreign = applied(UUID.randomUUID());

    List<Outcome> outcomes =
        bulk.execute(
            new BulkChangeApplicationsCommand(
                recruiter,
                job,
                new Action.Reject(RejectionReason.POSITION_FILLED),
                List.of(new Item(own, 3), new Item(foreign, 1), new Item(UUID.randomUUID(), 1))));

    assertThat(outcomes)
        .extracting(Outcome::result)
        .containsExactly(Result.OK, Result.NOT_FOUND, Result.NOT_FOUND);
    assertThat(sent)
        .singleElement()
        .isEqualTo(
            new DecideApplicationCommand(
                recruiter,
                own,
                DecideApplicationCommand.Decision.REJECTED,
                RejectionReason.POSITION_FILLED,
                3));
  }

  @Test
  void aBatchOfZeroMoreThanFiftyOrWithRepeatedItemsIsRejectedBeforeTouchingAnything() {
    List<Item> many = new ArrayList<>();
    for (int i = 0; i <= BulkChangeApplicationsCommand.MAX_ITEMS; i++) {
      many.add(new Item(UUID.randomUUID(), 1));
    }
    UUID same = applied(job);

    assertThatThrownBy(() -> move(List.of())).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> move(many)).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> move(List.of(new Item(same, 1), new Item(same, 1))))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(move(many.subList(0, 50))).hasSize(50);
    assertThat(sent).hasSize(0);
    assertThat(metrics).contains("invalid");
  }

  @Test
  void aStrangersJobAFlagThatIsOffAndANonRecruiterAreRefused() {
    UUID a = applied(job);
    var stranger = new AccountId(UUID.randomUUID());

    assertThatThrownBy(
            () ->
                bulk.execute(
                    new BulkChangeApplicationsCommand(
                        stranger,
                        job,
                        new Action.Move(PipelineStage.OFFER),
                        List.of(new Item(a, 1)))))
        .isInstanceOf(NotFoundException.class);
    flagOn = false;
    assertThatThrownBy(() -> move(List.of(new Item(a, 1)))).isInstanceOf(NotFoundException.class);
    flagOn = true;
    isRecruiter = false;
    assertThatThrownBy(() -> move(List.of(new Item(a, 1))))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(sent).isEmpty();
    assertThat(metrics).contains("not_found", "disabled", "forbidden");
  }

  @Test
  void aCommandWithoutItemsListIsTreatedAsEmptyAndRejected() {
    assertThatThrownBy(
            () ->
                bulk.execute(
                    new BulkChangeApplicationsCommand(
                        recruiter, job, new Action.Move(PipelineStage.NEW), null)))
        .isInstanceOf(ValidationFailedException.class);
  }
}
