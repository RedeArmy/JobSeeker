package com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings;

import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-JOB-06: una vacante
 * cerrada se archiva a los `archivalDelayDays` días de su cierre, y la única otra acción posible
 * sobre ella pasa a ser eliminarla (BR-JOB-08, BR-JOB-09). Archivar es del sistema y no se puede
 * programar (BR-JOB-14).
 *
 * <p>Cada vacante se escribe con *compare-and-set* sobre su versión: si su dueño la reabrió entre
 * leer y escribir, se omite y no se fuerza (BR-JOB-07). Es idempotente: una archivada ya no está
 * `CLOSED`, así que repetir la pasada no la vuelve a tocar.
 */
public class ArchiveExpiredClosedJobPostingsService
    implements ArchiveExpiredClosedJobPostingsUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(ArchiveExpiredClosedJobPostingsService.class);
  private static final String USE_CASE = "archive_expired_closed_job_postings";

  private final JobPostingStorePort postings;
  private final JobChange change;
  private final Clock clock;
  private final Duration delay;
  private final int batchSize;

  public ArchiveExpiredClosedJobPostingsService(
      JobPostingStorePort postings, JobChange change, Clock clock, Duration delay, int batchSize) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.change = Objects.requireNonNull(change, "change");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.delay = Objects.requireNonNull(delay, "delay");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("batchSize debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  @Override
  @Transactional
  public Result execute() {
    Instant now = clock.instant();
    List<JobPosting> expired = postings.findClosedUntil(now.minus(delay), batchSize);
    int archived = 0;
    for (JobPosting posting : expired) {
      // Archivar no exige requisitos, así que el tercer argumento no aplica.
      JobPosting moved = posting.transition(JobStatus.ARCHIVED, Initiator.SYSTEM, true, now);
      if (postings.updateIfVersion(moved, posting.version())) {
        change.publish(moved, JobPostingEvents.ARCHIVED);
        archived++;
      }
    }
    int skipped = expired.size() - archived;
    change.done(USE_CASE, archived > 0 ? "archived" : "nothing");
    if (!expired.isEmpty()) {
      LOG.info(
          "event=job_postings_archived archived={} skipped={} Vacantes cerradas archivadas",
          archived,
          skipped);
    }
    return new Result(archived, skipped);
  }
}
