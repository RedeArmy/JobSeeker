package com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts;

/** Revisa las búsquedas guardadas que ya tocan y avisa a quien tenga vacantes nuevas (REQ-C-02). */
public interface RunSavedJobSearchAlertsUseCase {

  /** Revisa hasta una tanda; si había más, la siguiente pasada continúa. */
  Result execute();

  /**
   * @param checked búsquedas revisadas
   * @param notified avisos enviados (a lo sumo uno por búsqueda con vacantes nuevas)
   * @param skipped las de una cuenta sin la bandera o sin la capacidad: no se tocan
   */
  record Result(int checked, int notified, int skipped) {}
}
