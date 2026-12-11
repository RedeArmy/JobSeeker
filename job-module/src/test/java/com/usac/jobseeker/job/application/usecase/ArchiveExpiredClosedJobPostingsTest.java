package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsService;
import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsUseCase.Result;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * BR-JOB-06 a 08 y BR-JOB-14: una cerrada se archiva sola al vencer el plazo, nunca antes, y una
 * reabierta no se toca.
 */
class ArchiveExpiredClosedJobPostingsTest {

  private static final long DAY = 86_400;

  private final JobFixture f = new JobFixture();
  private final ArchiveExpiredClosedJobPostingsService archive =
      new ArchiveExpiredClosedJobPostingsService(
          f.store, f.change, f.clock(), Duration.ofDays(4), 100);

  private JobStatus statusOf(JobPostingView view) {
    return f.store.postings.get(view.posting().id()).status();
  }

  @Test
  void aClosedPostingIsArchivedOnceItsDelayHasPassedAndNotBefore() {
    JobPostingView closed = JobStates.closed(f);

    f.advance(4 * DAY - 60);
    assertThat(archive.execute()).isEqualTo(new Result(0, 0));
    assertThat(statusOf(closed)).isEqualTo(JobStatus.CLOSED);

    f.advance(120);
    assertThat(archive.execute()).isEqualTo(new Result(1, 0));
    assertThat(statusOf(closed)).isEqualTo(JobStatus.ARCHIVED);
    assertThat(f.store.postings.get(closed.posting().id()).archivedAt()).isNotNull();
    assertThat(f.eventTypes()).endsWith(JobPostingEvents.ARCHIVED);
    assertThat(f.metrics)
        .contains("archive_expired_closed_job_postings:nothing")
        .endsWith("archive_expired_closed_job_postings:archived");
  }

  // Idempotente: lo archivado ya no está `CLOSED`, y repetir la pasada no emite nada.
  @Test
  void runningItAgainDoesNothing() {
    JobStates.closed(f);
    f.advance(5 * DAY);
    archive.execute();
    int events = f.events.size();

    assertThat(archive.execute()).isEqualTo(new Result(0, 0));
    assertThat(f.events).hasSize(events);
  }

  // BR-JOB-07: reabrir reinicia el conteo desde cero.
  @Test
  void aReopenedPostingIsNeverArchivedAndItsCountRestartsWhenClosedAgain() {
    JobPostingView closed = JobStates.closed(f);
    f.advance(3 * DAY);
    JobPostingView reopened = JobStates.transition(f, closed, JobStatus.PUBLISHED);
    f.advance(2 * DAY);

    assertThat(archive.execute().archived()).isZero();
    assertThat(statusOf(reopened)).isEqualTo(JobStatus.PUBLISHED);

    JobPostingView closedAgain = JobStates.transition(f, reopened, JobStatus.CLOSED);
    f.advance(3 * DAY);
    assertThat(archive.execute().archived()).isZero();
    f.advance(2 * DAY);
    assertThat(archive.execute().archived()).isOne();
    assertThat(statusOf(closedAgain)).isEqualTo(JobStatus.ARCHIVED);
  }

  // Si el dueño la reabre justo entre leer y escribir, gana él: se omite y no se fuerza.
  @Test
  void aPostingThatChangedBeforeBeingWrittenIsSkippedNotForced() {
    JobPostingView closed = JobStates.closed(f);
    f.advance(5 * DAY);
    f.store.loseTheRace = true;

    assertThat(archive.execute()).isEqualTo(new Result(0, 1));
    assertThat(statusOf(closed)).isEqualTo(JobStatus.CLOSED);
    assertThat(f.eventTypes()).doesNotContain(JobPostingEvents.ARCHIVED);
  }

  // Una tanda acota la transacción: lo que sobra se archiva en la pasada siguiente, las más viejas
  // primero.
  @Test
  void aBatchLimitsTheWorkAndTheOldestGoFirst() {
    ArchiveExpiredClosedJobPostingsService small =
        new ArchiveExpiredClosedJobPostingsService(
            f.store, f.change, f.clock(), Duration.ofDays(4), 1);
    JobPostingView older = JobStates.closed(f);
    f.advance(60);
    JobPostingView newer = JobStates.closed(f);
    f.advance(5 * DAY);

    assertThat(small.execute().archived()).isOne();
    assertThat(statusOf(older)).isEqualTo(JobStatus.ARCHIVED);
    assertThat(statusOf(newer)).isEqualTo(JobStatus.CLOSED);
    assertThat(small.execute().archived()).isOne();
    assertThat(statusOf(newer)).isEqualTo(JobStatus.ARCHIVED);
  }

  @Test
  void draftsPublishedAndDeletedPostingsAreNeverTouched() {
    JobPostingView draft = f.draft();
    JobPostingView published = JobStates.published(f);
    f.advance(30 * DAY);

    assertThat(archive.execute()).isEqualTo(new Result(0, 0));
    assertThat(statusOf(draft)).isEqualTo(JobStatus.DRAFT);
    assertThat(statusOf(published)).isEqualTo(JobStatus.PUBLISHED);
  }

  @Test
  void aNonPositiveBatchSizeIsRejected() {
    var testClock = f.clock();
    var delay = Duration.ofDays(4);
    assertThatThrownBy(
            () ->
                new ArchiveExpiredClosedJobPostingsService(f.store, f.change, testClock, delay, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
