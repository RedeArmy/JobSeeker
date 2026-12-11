package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionService;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsService;
import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsUseCase.Result;
import com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions.ListScheduledJobPostingTransitionsService;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionCommand;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionService;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingService;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduleState;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.domain.model.ScheduledTransition.SkipReason;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-JOB-12 a 20 y 29 por los casos de uso reales, sobre los dobles en memoria. */
class ScheduledTransitionsUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final List<AuditEntry> audits = new ArrayList<>();
  private boolean flagOn = true;

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagOn && FeatureFlags.SCHEDULED_TRANSITIONS.equals(flag);
        }
      };

  private final ScheduleJobPostingTransitionService schedule =
      new ScheduleJobPostingTransitionService(
          f.change,
          f.schedules,
          flags,
          audits::add,
          f.clock(),
          Duration.ofDays(365),
          UUID::randomUUID);
  private final CancelScheduledJobPostingTransitionService cancel =
      new CancelScheduledJobPostingTransitionService(
          f.change, f.schedules, flags, audits::add, f.clock());
  private final ListScheduledJobPostingTransitionsService list =
      new ListScheduledJobPostingTransitionsService(f.change, f.schedules, flags);
  private final TransitionJobPostingService transitions =
      new TransitionJobPostingService(f.change, f.gate, f.clock(), audits::add, f.schedules);

  private ExecuteScheduledJobPostingTransitionsService runner(Duration lateness) {
    return new ExecuteScheduledJobPostingTransitionsService(
        f.schedules,
        f.store,
        f.change,
        f.gate,
        f.capabilities,
        flags,
        f.successions,
        audits::add,
        f.clock(),
        lateness,
        50);
  }

  private ExecuteScheduledJobPostingTransitionsService runner() {
    return runner(Duration.ofHours(24));
  }

  private ScheduledTransition plan(
      JobPostingView view, JobStatus from, JobStatus to, Duration inFuture) {
    return schedule.execute(
        new ScheduleJobPostingTransitionCommand(
            f.owner, view.posting().id(), from, to, f.clock().instant().plus(inFuture)));
  }

  private JobPosting stored(JobPostingView view) {
    return f.store.postings.get(view.posting().id());
  }

  @Test
  void schedulingStoresAPendingRowAndAuditsIt() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());

    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));

    assertThat(made.state()).isEqualTo(ScheduleState.PENDING);
    assertThat(f.schedules.rows).containsKey(made.id());
    assertThat(f.schedules.locked).containsExactly(draft.posting().id());
    assertThat(audits).extracting(AuditEntry::action).contains("JOB_POSTING_TRANSITION_SCHEDULED");
  }

  // ADR-0033: con la bandera apagada la función no existe, y nada se guarda.
  @Test
  void withTheFlagOffEverythingIsNotFound() {
    JobPostingView draft = f.draft();
    flagOn = false;

    assertThatThrownBy(() -> plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(f.owner, draft.posting().id()))
        .isInstanceOf(NotFoundException.class);
    assertThat(f.schedules.rows).isEmpty();
  }

  // BR-JOB-01: una vacante ajena no existe; y sin la capacidad es 403.
  @Test
  void aStrangerSeesNothingAndANonRecruiterIsForbidden() {
    JobPostingView draft = f.draft();
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));

    assertThatThrownBy(
            () ->
                schedule.execute(
                    new ScheduleJobPostingTransitionCommand(
                        f.stranger,
                        draft.posting().id(),
                        JobStatus.DRAFT,
                        JobStatus.PUBLISHED,
                        f.clock().instant().plus(Duration.ofDays(1)))))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(f.stranger, draft.posting().id()))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () ->
                cancel.execute(
                    new CancelScheduledJobPostingTransitionUseCase.Command(
                        f.stranger, draft.posting().id(), made.id())))
        .isInstanceOf(NotFoundException.class);
    AccountId nobody = new AccountId(UUID.randomUUID());
    assertThatThrownBy(() -> list.execute(nobody, draft.posting().id()))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void anInvalidScheduleChangesNothing() {
    JobPostingView draft = f.draft();

    assertThatThrownBy(
            () -> plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofSeconds(5)))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(f.schedules.rows).isEmpty();
  }

  // BR-JOB-15: programar de nuevo el mismo destino cancela la anterior; queda una sola pendiente.
  @Test
  void schedulingTheSameDestinationAgainReplacesThePendingOne() {
    JobPostingView draft = f.draft();
    ScheduledTransition first =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));
    ScheduledTransition second =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(2));

    assertThat(f.schedules.get(first.id()).state()).isEqualTo(ScheduleState.CANCELLED);
    assertThat(f.schedules.findPending(draft.posting().id())).containsExactly(second);
  }

  // BR-JOB-18: cancelar cuando se quiera, pero solo lo que sigue pendiente.
  @Test
  void aPendingScheduleCanBeCancelledOnlyOnce() {
    JobPostingView draft = f.draft();
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));
    var command =
        new CancelScheduledJobPostingTransitionUseCase.Command(
            f.owner, draft.posting().id(), made.id());

    cancel.execute(command);

    assertThat(f.schedules.get(made.id()).state()).isEqualTo(ScheduleState.CANCELLED);
    assertThat(audits).extracting(AuditEntry::action).contains("JOB_POSTING_TRANSITION_CANCELLED");
    assertThatThrownBy(() -> cancel.execute(command)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void theListShowsTheMostRecentOnesOfThePostingOnly() {
    JobPostingView one = f.draft();
    JobPostingView other = f.draft();
    ScheduledTransition mine = plan(one, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));
    plan(other, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));

    assertThat(list.execute(f.owner, one.posting().id())).containsExactly(mine);
  }

  // BR-JOB-12 y 19: publicar mañana y cerrar en una semana, todo por adelantado.
  @Test
  void aChainRunsStepByStepAsItsDatesArrive() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(1));
    plan(draft, JobStatus.PUBLISHED, JobStatus.CLOSED, Duration.ofDays(7));

    assertThat(runner().execute()).isEqualTo(new Result(0, 0, 0));
    f.advance(Duration.ofDays(1).toSeconds() + 1);
    assertThat(runner().execute()).isEqualTo(new Result(1, 0, 0));
    assertThat(stored(draft).status()).isEqualTo(JobStatus.PUBLISHED);
    assertThat(f.eventTypes()).contains("job.posting_published");

    f.advance(Duration.ofDays(6).toSeconds());
    assertThat(runner().execute()).isEqualTo(new Result(1, 0, 0));
    assertThat(stored(draft).status()).isEqualTo(JobStatus.CLOSED);
    assertThat(f.eventTypes()).contains("job.posting_closed");
    assertThat(audits).extracting(AuditEntry::action).contains("JOB_POSTING_STATUS_CHANGED");
  }

  // BR-JOB-16: si el estado ya no es el esperado, se omite y se avisa; nunca se fuerza.
  @Test
  void aScheduleWhoseExpectedStateChangedIsSkippedAndTheOwnerIsTold() {
    JobPostingView published = JobStates.published(f);
    ScheduledTransition made =
        plan(published, JobStatus.PUBLISHED, JobStatus.CLOSED, Duration.ofHours(2));
    // El dueño la cierra a mano desde otro lado y la vuelve a abrir: ya no hay nada que cerrar a
    // la hora, pero el estado de origen sí coincide; para probar la omisión se la deja en cerrada.
    JobPosting closedNow =
        stored(published)
            .transition(
                JobStatus.CLOSED,
                com.usac.jobseeker.job.domain.model.Initiator.OWNER,
                true,
                f.clock().instant());
    f.store.postings.put(closedNow.id(), closedNow);
    f.advance(Duration.ofHours(3).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.STATE_CHANGED);
    assertThat(f.successions.notices).containsExactly("SCHEDULED_TRANSITION_SKIPPED");
    assertThat(stored(published).status()).isEqualTo(JobStatus.CLOSED);
  }

  // BR-JOB-29: tras una caída larga, ejecutar fuera de su día es peor que no hacerlo.
  @Test
  void aVeryLateScheduleExpiresInsteadOfRunning() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.advance(Duration.ofHours(1).toSeconds() + Duration.ofHours(25).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.EXPIRED);
    assertThat(stored(draft).status()).isEqualTo(JobStatus.DRAFT);
  }

  // ADR-0033: con la bandera apagada no se ejecuta ni se pierde; reanuda al encenderla.
  @Test
  void withTheFlagOffTheScheduleStaysPendingAndResumesLater() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.advance(Duration.ofHours(2).toSeconds());
    flagOn = false;

    assertThat(runner().execute()).isEqualTo(new Result(0, 0, 1));
    assertThat(f.schedules.get(made.id()).isPending()).isTrue();

    flagOn = true;
    assertThat(runner().execute()).isEqualTo(new Result(1, 0, 0));
    assertThat(stored(draft).status()).isEqualTo(JobStatus.PUBLISHED);
  }

  // Una escritura simultánea (compare-and-set perdido) deja la pendiente para la pasada siguiente.
  @Test
  void aLostRaceLeavesTheScheduleForTheNextPass() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.advance(Duration.ofHours(2).toSeconds());
    f.store.loseTheRace = true;

    assertThat(runner().execute()).isEqualTo(new Result(0, 0, 1));
    assertThat(f.schedules.get(made.id()).isPending()).isTrue();
    assertThat(f.eventTypes()).doesNotContain("job.posting_published");
  }

  // BR-JOB-02: publicar sin requisitos no se fuerza; se omite con su motivo.
  @Test
  void publishingWithoutARequirementIsSkipped() {
    JobPostingView draft = f.draft();
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.advance(Duration.ofHours(2).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.REQUIRED_TO_PUBLISH);
  }

  // REQ-R-10: la puerta de publicar también aplica a lo programado.
  @Test
  void publishingIsStillBehindTheTrustGate() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.standings.put(f.owner, RecruiterVerification.SUSPENDED);
    f.advance(Duration.ofHours(2).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.PUBLISHING_DENIED);
  }

  @Test
  void aDeletedPostingMakesItsScheduleSkippedWithoutANotice() {
    JobPostingView draft = f.draft();
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.store.postings.remove(draft.posting().id());
    f.advance(Duration.ofHours(2).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.POSTING_GONE);
    assertThat(f.successions.notices).isEmpty();
  }

  @Test
  void anOwnerWhoIsNoLongerARecruiterIsSkipped() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition made =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofHours(1));
    f.capabilities.recruiters.remove(f.owner);
    f.advance(Duration.ofHours(2).toSeconds());

    assertThat(runner().execute()).isEqualTo(new Result(0, 1, 0));
    assertThat(f.schedules.get(made.id()).skipReason()).isEqualTo(SkipReason.OWNER_NOT_RECRUITER);
  }

  // BR-JOB-17: hacerlo a mano cancela lo programado hacia ese mismo destino.
  @Test
  void aManualTransitionCancelsThePendingOneToTheSameDestination() {
    JobPostingView draft = JobStates.withSkill(f, f.draft());
    ScheduledTransition publishLater =
        plan(draft, JobStatus.DRAFT, JobStatus.PUBLISHED, Duration.ofDays(3));
    ScheduledTransition closeLater =
        plan(draft, JobStatus.PUBLISHED, JobStatus.CLOSED, Duration.ofDays(5));

    JobStates.transition(f, draft, JobStatus.PUBLISHED);

    assertThat(f.schedules.get(publishLater.id()).state()).isEqualTo(ScheduleState.CANCELLED);
    assertThat(f.schedules.get(closeLater.id()).isPending()).isTrue();
  }

  @Test
  void theBatchSizeMustBePositive() {
    assertThatThrownBy(
            () ->
                new ExecuteScheduledJobPostingTransitionsService(
                    f.schedules,
                    f.store,
                    f.change,
                    f.gate,
                    f.capabilities,
                    flags,
                    f.successions,
                    audits::add,
                    f.clock(),
                    Duration.ofHours(24),
                    0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
