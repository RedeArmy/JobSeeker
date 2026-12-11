package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduleState;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las programaciones contra la tabla real: unicidad, resolución condicional y barrido de vencidas.
 */
class JdbcScheduledTransitionRepositoryTest {

  private static final Instant T0 = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
  private final JdbcScheduledTransitionRepository store =
      new JdbcScheduledTransitionRepository(jdbc);
  private JobPostingId posting;

  @BeforeEach
  void newPosting() {
    AccountId owner = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", owner.value())
        .update();
    posting = new JobPostingId(UUID.randomUUID());
    postings.insert(
        JobPosting.create(
            posting,
            owner,
            JobDetails.of("Backend", "d", WorkModality.REMOTE, "GT", null, null, null, null),
            T0));
  }

  private ScheduledTransition schedule(JobStatus from, JobStatus to, Instant at) {
    return ScheduledTransition.pending(UUID.randomUUID(), posting, from, to, at, T0);
  }

  @Test
  void aScheduleIsReadBackWithEveryField() {
    ScheduledTransition made =
        schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plus(1, ChronoUnit.DAYS));

    store.insert(made);

    assertThat(store.findPending(posting)).containsExactly(made);
    assertThat(store.findRecent(posting, 5)).containsExactly(made);
  }

  // BR-JOB-15: el índice parcial es la última defensa de una pendiente por destino.
  @Test
  void onlyOnePendingPerDestinationAndPostingIsAllowed() {
    store.insert(schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plusSeconds(100)));

    var input2 = schedule(JobStatus.CLOSED, JobStatus.PUBLISHED, T0.plusSeconds(200));
    assertThatThrownBy(() -> store.insert(input2))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void aResolvedOneNoLongerBlocksANewOneToTheSameDestination() {
    ScheduledTransition first = schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plusSeconds(100));
    store.insert(first);
    assertThat(store.cancelPendingTo(posting, JobStatus.PUBLISHED, T0)).isEqualTo(1);

    store.insert(schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plusSeconds(200)));

    assertThat(store.findPending(posting)).hasSize(1);
    assertThat(store.findRecent(posting, 5)).hasSize(2);
  }

  @Test
  void theCatalogIsRepeatedByTheDatabase() {
    var input1 = schedule(JobStatus.CLOSED, JobStatus.ARCHIVED, T0.plusSeconds(100));
    assertThatThrownBy(() -> store.insert(input1))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void cancellingIsConditionalOnPendingAndOnThePosting() {
    ScheduledTransition made = schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plusSeconds(100));
    store.insert(made);

    assertThat(store.cancel(made.id(), new JobPostingId(UUID.randomUUID()), T0)).isFalse();
    assertThat(store.cancel(made.id(), posting, T0)).isTrue();
    assertThat(store.cancel(made.id(), posting, T0)).isFalse();
    assertThat(store.findRecent(posting, 5))
        .singleElement()
        .satisfies(
            s -> {
              assertThat(s.state()).isEqualTo(ScheduleState.CANCELLED);
              assertThat(s.resolvedAt()).isEqualTo(T0);
            });
  }

  @Test
  void theSweepTakesOnlyDueOnesOldestFirstAndBoundedByTheLimit() {
    ScheduledTransition later = schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.minusSeconds(10));
    ScheduledTransition earlier =
        schedule(JobStatus.PUBLISHED, JobStatus.CLOSED, T0.minusSeconds(500));
    ScheduledTransition future =
        schedule(JobStatus.ARCHIVED, JobStatus.DELETED, T0.plusSeconds(500));
    List.of(later, earlier, future).forEach(store::insert);

    List<ScheduledTransition> due = store.claimDue(T0, 10).stream().filter(this::mine).toList();

    assertThat(due).containsExactly(earlier, later);
    assertThat(store.claimDue(T0, 1)).hasSize(1);
  }

  @Test
  void executedAndSkippedAreResolvedOnceAndCarryTheirReason() {
    ScheduledTransition ran = schedule(JobStatus.DRAFT, JobStatus.PUBLISHED, T0.plusSeconds(1));
    ScheduledTransition missed = schedule(JobStatus.PUBLISHED, JobStatus.CLOSED, T0.plusSeconds(2));
    store.insert(ran);
    store.insert(missed);

    store.markExecuted(ran.id(), T0.plusSeconds(5));
    store.markSkipped(missed.id(), ScheduledTransition.SkipReason.EXPIRED, T0.plusSeconds(6));
    // Resolver otra vez no cambia nada: la condición es `state = 'PENDING'`.
    store.markSkipped(ran.id(), ScheduledTransition.SkipReason.STATE_CHANGED, T0.plusSeconds(7));

    List<ScheduledTransition> all = store.findRecent(posting, 5);
    assertThat(all)
        .extracting(ScheduledTransition::state)
        .containsExactlyInAnyOrder(ScheduleState.EXECUTED, ScheduleState.SKIPPED);
    assertThat(all)
        .filteredOn(s -> s.state() == ScheduleState.SKIPPED)
        .singleElement()
        .extracting(ScheduledTransition::skipReason)
        .isEqualTo(ScheduledTransition.SkipReason.EXPIRED);
    assertThat(store.findPending(posting)).isEmpty();
  }

  @Test
  void theLockOfAPostingCanBeTakenInsideATransaction() {
    org.springframework.jdbc.datasource.DataSourceTransactionManager tx =
        new org.springframework.jdbc.datasource.DataSourceTransactionManager(
            JobPostgres.dataSource());
    new org.springframework.transaction.support.TransactionTemplate(tx)
        .executeWithoutResult(status -> store.lockSchedulesOf(posting));
    assertThat(store.findPending(posting)).isEmpty();
  }

  private boolean mine(ScheduledTransition s) {
    return s.jobPostingId().equals(posting);
  }
}
