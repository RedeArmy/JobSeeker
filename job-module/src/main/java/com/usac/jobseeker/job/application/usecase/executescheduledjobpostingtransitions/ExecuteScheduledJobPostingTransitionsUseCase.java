package com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions;

/**
 * Ejecuta las transiciones programadas cuya fecha llegó (BR-JOB-12, 16 y 29). Lo dispara un reloj.
 */
public interface ExecuteScheduledJobPostingTransitionsUseCase {

  /** Procesa hasta una tanda; si había más, la siguiente pasada continúa. */
  Result execute();

  /**
   * @param executed las que cambiaron el estado de su vacante
   * @param skipped las que ya no aplicaban (BR-JOB-16, BR-JOB-29)
   * @param deferred las que se dejaron pendientes: bandera apagada o una escritura simultánea
   */
  record Result(int executed, int skipped, int deferred) {}
}
