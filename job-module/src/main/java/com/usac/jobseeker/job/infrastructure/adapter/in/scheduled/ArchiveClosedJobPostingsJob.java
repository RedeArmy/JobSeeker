package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara el archivado de vacantes cerradas (BR-JOB-06). El `@Scheduled` vive aquí y no en el caso
 * de uso (ARCH-09). Cada hora: el plazo se mide en días, así que una vacante archivada con una hora
 * de retraso no se nota, y el planificador arrienda el trabajo para que dos instancias no lo
 * repitan.
 */
public class ArchiveClosedJobPostingsJob {

  private static final Logger LOG = LoggerFactory.getLogger(ArchiveClosedJobPostingsJob.class);

  private final ArchiveExpiredClosedJobPostingsUseCase archive;

  public ArchiveClosedJobPostingsJob(ArchiveExpiredClosedJobPostingsUseCase archive) {
    this.archive = Objects.requireNonNull(archive, "archive");
  }

  // Un fallo (la base no responde) no debe tumbar el planificador: se registra y la hora siguiente
  // se repite.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  @Scheduled(
      initialDelayString = "${jobseeker.job.lifecycle.archival-initial-delay:5m}",
      fixedDelayString = "${jobseeker.job.lifecycle.archival-interval:1h}")
  public void run() {
    try {
      archive.execute();
    } catch (RuntimeException failure) {
      LOG.error("event=job_postings_archive_failed Falló el archivado de vacantes", failure);
    }
  }
}
