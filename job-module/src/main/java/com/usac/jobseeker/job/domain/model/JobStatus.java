package com.usac.jobseeker.job.domain.model;

import java.util.Map;
import java.util.Set;

/**
 * La máquina de estados de la vacante (BR-JOB-03, BR-JOB-06 a 09 y 11). La tabla de transiciones es
 * **la única fuente** de qué puede pasar: ni el caso de uso ni la base repiten la regla, y una
 * prueba exhaustiva recorre todos los pares posibles.
 *
 * <pre>
 * DRAFT → PUBLISHED, DELETED          (dueño; publicar también programado, BR-JOB-12)
 * PUBLISHED → CLOSED                  (dueño; también programado)
 * CLOSED → PUBLISHED                  (dueño; reabrir cancela el conteo, BR-JOB-07; también programado)
 * CLOSED → ARCHIVED                   (solo el sistema, BR-JOB-14)
 * ARCHIVED → DELETED                  (dueño; borrado lógico, BR-JOB-09; también programado)
 * DELETED                             (terminal)
 * </pre>
 */
public enum JobStatus {
  DRAFT,
  PUBLISHED,
  CLOSED,
  ARCHIVED,
  DELETED;

  // Quién puede disparar cada par. Cerrar una publicada también lo hace el sistema cuando la cuenta
  // dueña se anonimiza (BR-JOB-23): nadie atendería sus postulaciones.
  private static final Map<JobStatus, Map<JobStatus, Set<Initiator>>> TRANSITIONS =
      Map.of(
          DRAFT,
              Map.of(
                  PUBLISHED, Set.of(Initiator.OWNER, Initiator.SCHEDULED),
                  DELETED, Set.of(Initiator.OWNER)),
          PUBLISHED, Map.of(CLOSED, Set.of(Initiator.OWNER, Initiator.SYSTEM, Initiator.SCHEDULED)),
          CLOSED,
              Map.of(
                  PUBLISHED, Set.of(Initiator.OWNER, Initiator.SCHEDULED),
                  ARCHIVED, Set.of(Initiator.SYSTEM)),
          ARCHIVED, Map.of(DELETED, Set.of(Initiator.OWNER, Initiator.SCHEDULED)),
          DELETED, Map.of());

  /** Los estados que ven los candidatos en el listado general (BR-JOB-11). */
  private static final Set<JobStatus> VISIBLE_TO_CANDIDATES = Set.of(PUBLISHED, CLOSED);

  /** Si el par `(this, to)` existe y lo puede disparar `by`. */
  public boolean canMoveTo(JobStatus to, Initiator by) {
    return TRANSITIONS.get(this).getOrDefault(to, Set.of()).contains(by);
  }

  /**
   * Si el par existe, con independencia de quién lo dispare: distingue «no existe» de «no puedes».
   */
  public boolean isKnownTransition(JobStatus to) {
    return TRANSITIONS.get(this).containsKey(to);
  }

  /** Si un candidato puede ver la vacante en este estado (BR-JOB-11). */
  public boolean isVisibleToCandidates() {
    return VISIBLE_TO_CANDIDATES.contains(this);
  }

  /** Si el dueño puede editar los datos y los requisitos: no así archivada ni eliminada. */
  public boolean isEditable() {
    return this == DRAFT || this == PUBLISHED || this == CLOSED;
  }
}
