package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import java.util.Map;

/**
 * Lo que se le dice al candidato por cada regla de elegibilidad que incumple (BR-ELIG-03): si le
 * falta el dato, qué completar y dónde (BR-ELIG-08); si no cumple, qué pide la vacante, sin el
 * umbral exacto, que el candidato ya ve en la ficha si el reclutador lo publicó.
 */
final class EligibilityMessages {

  private static final String CANDIDATE_PROFILE = "/app/candidate-profile";
  private static final String PROFESSIONAL_PROFILE = "/app/profile";

  /** Qué dato pide cada tipo de regla, en una frase. */
  private static final Map<String, String> WHAT =
      Map.of(
          "COUNTRY_OF_RESIDENCE", "tu país de residencia",
          "WORK_AUTHORIZATION", "los países donde puedes trabajar",
          "ACADEMIC_LEVEL", "tu formación terminada",
          "YEARS_OF_EXPERIENCE", "tu experiencia laboral",
          "MODALITY", "la modalidad de trabajo que buscas",
          "AVAILABILITY_SCHEDULE", "la jornada que prefieres",
          "LANGUAGE_PROFICIENCY", "tus idiomas y su nivel",
          "RELOCATION_WILLINGNESS", "tu disposición a reubicarte",
          "SALARY_EXPECTATION", "tu expectativa salarial");

  private EligibilityMessages() {}

  /** El texto para una regla incumplida. */
  static String describe(UnmetRule rule) {
    String what = WHAT.getOrDefault(rule.ruleType(), "un dato de tu perfil");
    return switch (rule.reason()) {
      case "MISSING_DATA" -> "Completa " + what + ".";
      case "NOT_COMPARABLE" ->
          "La vacante paga en otra moneda o periodo que tu expectativa salarial.";
      default -> "La vacante pide algo distinto en " + what + ".";
    };
  }

  /** Dónde se completa el dato: la experiencia y la formación son del perfil profesional. */
  static String where(UnmetRule rule) {
    return switch (rule.ruleType()) {
      case "ACADEMIC_LEVEL", "YEARS_OF_EXPERIENCE" -> PROFESSIONAL_PROFILE;
      default -> CANDIDATE_PROFILE;
    };
  }
}
