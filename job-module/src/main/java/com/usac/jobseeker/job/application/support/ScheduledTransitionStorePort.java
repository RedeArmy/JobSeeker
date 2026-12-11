package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Puerto de salida de las transiciones programadas (BR-JOB-12 a 20). */
public interface ScheduledTransitionStorePort {

  /**
   * Toma un candado de transacción propio de la vacante: dos programaciones simultáneas de la misma
   * vacante se ponen en fila, y la validación de la cadena ve siempre lo que dejó la anterior.
   */
  void lockSchedulesOf(JobPostingId posting);

  /** Las pendientes de la vacante, por fecha. */
  List<ScheduledTransition> findPending(JobPostingId posting);

  /** Las más recientes de la vacante en cualquier estado, para mostrarlas. */
  List<ScheduledTransition> findRecent(JobPostingId posting, int limit);

  void insert(ScheduledTransition schedule);

  /**
   * Cancela una pendiente de esa vacante; `false` si no existe, no es suya o ya no está pendiente.
   */
  boolean cancel(UUID id, JobPostingId posting, Instant now);

  /** Cancela la pendiente hacia ese destino, si la hay (BR-JOB-15 y 17); devuelve cuántas. */
  int cancelPendingTo(JobPostingId posting, JobStatus to, Instant now);

  /**
   * Las pendientes cuya fecha ya llegó, de la más antigua a la más reciente y como mucho `limit`,
   * con el candado de la fila para que dos instancias no tomen la misma.
   */
  List<ScheduledTransition> claimDue(Instant now, int limit);

  void markExecuted(UUID id, Instant now);

  void markSkipped(UUID id, ScheduledTransition.SkipReason reason, Instant now);
}
