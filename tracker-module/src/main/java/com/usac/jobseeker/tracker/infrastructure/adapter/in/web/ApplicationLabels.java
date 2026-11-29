package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Lo que el candidato lee de su postulación (BR-TRACK-03): mientras sigue en proceso, la columna
 * del tablero en español; al terminar, su final. Nunca el motivo de un descarte, que `ats` ni
 * siquiera le entrega, ni un estado interno del reclutador.
 */
final class ApplicationLabels {

  private static final Map<String, String> STAGES =
      Map.of(
          "NEW", "Recibida",
          "REVIEW", "En revisión",
          "INTERVIEW", "Entrevista",
          "OFFER", "Oferta");

  private static final Map<String, String> ENDINGS =
      Map.of(
          "HIRED", "Contratado",
          "REJECTED", "No continúa",
          "WITHDRAWN", "Retirada");

  private static final Map<String, String> JOB_STATUSES =
      Map.of(
          "CLOSED", "Cerrada",
          "ARCHIVED", "Archivada",
          "DELETED", "Eliminada");

  private static final DateTimeFormatter UTC_DAY =
      DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  private ApplicationLabels() {}

  /**
   * «Entrevista» mientras está en proceso; «No continúa», «Contratado» o «Retirada» al terminar.
   */
  static String publicState(String status, String stage) {
    return "ACTIVE".equals(status)
        ? STAGES.getOrDefault(stage, stage)
        : ENDINGS.getOrDefault(status, status);
  }

  /** Solo cuando la vacante ya no está publicada: la marca que explica por qué no se ve igual. */
  static String jobMark(String jobStatus) {
    return jobStatus == null ? "No disponible" : JOB_STATUSES.get(jobStatus);
  }

  static String day(Instant instant) {
    return instant == null ? "" : UTC_DAY.format(instant);
  }
}
