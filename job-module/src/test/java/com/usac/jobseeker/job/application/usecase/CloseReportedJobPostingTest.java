package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.closereportedjobposting.CloseReportedJobPostingService;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** REQ-P-05: la vacante que un operador retira tras una denuncia se cierra, y nada más. */
class CloseReportedJobPostingTest {

  private final JobFixture f = new JobFixture();
  private final CloseReportedJobPostingService close =
      new CloseReportedJobPostingService(f.store, f.change, f.clock());

  private JobStatus statusOf(JobPostingView view) {
    return f.store.postings.get(view.posting().id()).status();
  }

  @Test
  void aPublishedPostingIsClosedBySystemAndTheEventIsPublished() {
    JobPostingView published = JobStates.published(f);

    assertThat(close.execute(published.posting().id())).isTrue();

    assertThat(statusOf(published)).isEqualTo(JobStatus.CLOSED);
    assertThat(f.eventTypes()).endsWith(JobPostingEvents.CLOSED);
    assertThat(f.metrics).endsWith("close_reported_job_posting:closed");
  }

  @Test
  void anythingThatIsNotPublishedOrDoesNotExistIsLeftAlone() {
    JobPostingView draft = f.draft();
    JobPostingView closed = JobStates.closed(f);
    int events = f.events.size();

    assertThat(close.execute(draft.posting().id())).isFalse();
    assertThat(close.execute(closed.posting().id())).isFalse();
    assertThat(close.execute(new JobPostingId(UUID.randomUUID()))).isFalse();

    assertThat(statusOf(draft)).isEqualTo(JobStatus.DRAFT);
    assertThat(f.events).hasSize(events);
  }

  // Si el dueño la cambió justo antes, gana él: se omite y no se fuerza.
  @Test
  void aPostingThatChangedBeforeBeingWrittenIsSkipped() {
    JobPostingView published = JobStates.published(f);
    f.store.loseTheRace = true;

    assertThat(close.execute(published.posting().id())).isFalse();

    assertThat(statusOf(published)).isEqualTo(JobStatus.PUBLISHED);
    assertThat(f.metrics).endsWith("close_reported_job_posting:skipped");
  }
}
