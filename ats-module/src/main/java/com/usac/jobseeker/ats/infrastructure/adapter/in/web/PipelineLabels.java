package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Las etiquetas en español del pipeline del reclutador. El reclutador ve también lo interno: el
 * motivo de un descarte (D5) y el desglose del puntaje (BR-MATCH-02), que el candidato no ve.
 */
final class PipelineLabels {

  /** Las columnas públicas del tablero, en su orden (D1, BR-TRACK-03). */
  static final List<String> COLUMNS = List.of("NEW", "REVIEW", "INTERVIEW", "OFFER");

  private static final Map<String, String> STAGES =
      Map.of(
          "NEW", "Recibida",
          "REVIEW", "En revisión",
          "INTERVIEW", "Entrevista",
          "OFFER", "Oferta");

  private static final Map<String, String> STATUSES =
      Map.of(
          "ACTIVE", "En proceso",
          "HIRED", "Contratado",
          "REJECTED", "Descartado",
          "WITHDRAWN", "Retirada por el candidato");

  /** El catálogo de D5, en el orden en que se ofrece. */
  static final List<Map.Entry<String, String>> REASONS =
      List.of(
          Map.entry("NOT_A_FIT", "No encaja con el puesto"),
          Map.entry("POSITION_FILLED", "El puesto ya se cubrió"),
          Map.entry("CANDIDATE_UNRESPONSIVE", "Dejó de responder"),
          Map.entry("OTHER", "Otro motivo"));

  private static final Map<String, String> DIMENSIONS =
      Map.of(
          "SKILLS", "Habilidades",
          "EXPERIENCE", "Experiencia",
          "EDUCATION", "Formación",
          "LOCATION_MODALITY", "Ubicación y modalidad",
          "SALARY", "Salario",
          "LANGUAGES", "Idiomas");

  private static final Map<String, String> DIMENSION_STATUSES =
      Map.of(
          "AVAILABLE", "Comparada",
          "NOT_DECLARED", "El candidato no lo declaró",
          "NOT_APPLICABLE", "La vacante no lo pide",
          "NOT_COMPARABLE", "No comparable");

  private static final DateTimeFormatter UTC_DAY =
      DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  private PipelineLabels() {}

  static String stage(String code) {
    return STAGES.getOrDefault(code, code);
  }

  static String status(String code) {
    return STATUSES.getOrDefault(code, code);
  }

  static String reason(String code) {
    if (code == null) {
      return null;
    }
    return REASONS.stream()
        .filter(e -> e.getKey().equals(code))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElse(code);
  }

  static String dimension(String code) {
    return DIMENSIONS.getOrDefault(code, code);
  }

  static String dimensionStatus(String code) {
    return DIMENSION_STATUSES.getOrDefault(code, code);
  }

  /**
   * «73 %», con «preliminar» mientras no haya calibración (ADR-0030), o «Puntaje pendiente» si
   * falta un vector: nunca un número a medias.
   */
  static String score(ApplicantScoresPort.Score score) {
    if (score == null || score.isPending()) {
      return "Puntaje pendiente";
    }
    String value = Math.round(score.overall()) + " %";
    return score.calibrated() ? value : value + " · preliminar";
  }

  static String day(Instant instant) {
    return instant == null ? "" : UTC_DAY.format(instant);
  }
}
