package com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings;

/**
 * Archiva las vacantes cerradas cuyo plazo venció (BR-JOB-06). Lo dispara un reloj, no una persona.
 */
public interface ArchiveExpiredClosedJobPostingsUseCase {

  /** Archiva hasta una tanda; si había más, la siguiente pasada continúa. */
  Result execute();

  /**
   * @param archived las vacantes que pasaron a `ARCHIVED`
   * @param skipped las que otra escritura (p. ej. reabrir) cambió justo antes: se omiten, nunca se
   *     fuerzan
   */
  record Result(int archived, int skipped) {}
}
