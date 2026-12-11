package com.usac.jobseeker.job.application.usecase.closereportedjobposting;

import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Un operador actuó sobre una
 * denuncia de una vacante (REQ-P-05): si sigue publicada se cierra, con el iniciador `SYSTEM` como
 * otros cierres que no decide el dueño (BR-JOB-23). Cerrar, y no eliminar, conserva las
 * postulaciones ya recibidas (BR-JOB-03, BR-JOB-09). Idempotente: una cerrada, archivada o
 * inexistente no se toca, y si el dueño la cambió justo antes se omite en vez de forzarla.
 */
public class CloseReportedJobPostingService implements CloseReportedJobPostingUseCase {

  private static final String USE_CASE = "close_reported_job_posting";

  private final JobPostingStorePort postings;
  private final JobChange change;
  private final Clock clock;

  public CloseReportedJobPostingService(
      JobPostingStorePort postings, JobChange change, Clock clock) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.change = Objects.requireNonNull(change, "change");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public boolean execute(JobPostingId id) {
    JobPosting posting =
        postings.findById(id).filter(p -> p.status() == JobStatus.PUBLISHED).orElse(null);
    if (posting == null) {
      change.done(USE_CASE, "nothing");
      return false;
    }
    // Cerrar no exige requisitos, así que el tercer argumento no aplica.
    JobPosting closed =
        posting.transition(JobStatus.CLOSED, Initiator.SYSTEM, true, clock.instant());
    if (!postings.updateIfVersion(closed, posting.version())) {
      change.done(USE_CASE, "skipped");
      return false;
    }
    change.publish(closed, JobPostingEvents.CLOSED);
    change.done(USE_CASE, "closed");
    return true;
  }
}
