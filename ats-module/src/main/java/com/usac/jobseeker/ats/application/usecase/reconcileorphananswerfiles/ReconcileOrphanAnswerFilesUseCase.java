package com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles;

/** Quita los archivos de respuesta que nadie usa: subidos y abandonados, o sin fila (ADR-0021). */
public interface ReconcileOrphanAnswerFilesUseCase {

  /**
   * @param expired filas sin usar vencidas que se quitaron
   * @param scanned objetos del almacén revisados
   * @param orphans objetos sin fila encontrados
   * @param deleted objetos borrados en total
   * @param halted había demasiados huérfanos de golpe: no se borró ninguno del almacén
   */
  record Result(int expired, int scanned, int orphans, int deleted, boolean halted) {}

  /**
   * @throws com.usac.jobseeker.common.domain.error.UpstreamUnavailableException si el almacén no
   *     responde; la pasada se reintenta más tarde
   */
  Result execute();
}
