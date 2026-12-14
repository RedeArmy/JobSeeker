package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.matching.domain.model.Availability;
import com.usac.jobseeker.matching.domain.model.DataStatus;
import com.usac.jobseeker.matching.domain.model.Dimension;
import java.util.Map;

/** Los textos en español de las pantallas de compatibilidad. */
final class MatchingLabels {

  // El nivel llega como texto: es del dominio de `cv` y aquí no se importa (ARCH-04).
  private static final Map<String, String> EDUCATION_LEVELS =
      Map.of(
          "SECONDARY", "Educación media",
          "TECHNICAL", "Técnico",
          "BACHELOR", "Licenciatura o grado",
          "POSTGRAD_SPECIALIZATION", "Especialización o postgrado",
          "MASTERS", "Maestría",
          "DOCTORATE", "Doctorado");

  private MatchingLabels() {}

  static String dimension(Dimension dimension) {
    return switch (dimension) {
      case SKILLS -> "Habilidades";
      case EXPERIENCE -> "Experiencia";
      case EDUCATION -> "Formación";
      case LOCATION_MODALITY -> "Ubicación y modalidad";
      case SALARY -> "Salario";
      case LANGUAGES -> "Idiomas";
    };
  }

  /** Quien mira es el candidato o un reclutador: cambia a quién se le dice que no lo declaró. */
  static String status(DataStatus status, boolean ownProfile) {
    return switch (status) {
      case AVAILABLE -> "Comparada";
      case NOT_DECLARED -> ownProfile ? "No lo declaraste" : "El candidato no lo declaró";
      case NOT_APPLICABLE -> "La vacante no lo pide";
      case NOT_COMPARABLE -> "No comparable";
    };
  }

  static String education(String level) {
    return level == null ? null : EDUCATION_LEVELS.getOrDefault(level, level);
  }

  /** BR-ELIG-12: la regla incumplida en palabras del reclutador. */
  static String eligibilityRule(String ruleType) {
    return switch (ruleType) {
      case "COUNTRY_OF_RESIDENCE" -> "País de residencia";
      case "WORK_AUTHORIZATION" -> "Autorización de trabajo";
      case "ACADEMIC_LEVEL" -> "Formación terminada";
      case "YEARS_OF_EXPERIENCE" -> "Años de experiencia";
      case "MODALITY" -> "Modalidad";
      case "AVAILABILITY_SCHEDULE" -> "Jornada";
      case "LANGUAGE_PROFICIENCY" -> "Idioma";
      case "RELOCATION_WILLINGNESS" -> "Disposición a reubicarse";
      case "SALARY_EXPECTATION" -> "Expectativa salarial";
      default -> ruleType;
    };
  }

  /** `UNSET` no se pinta: es también lo que ve quien el candidato excluyó (BR-VIS-06). */
  static String availability(Availability availability) {
    return switch (availability) {
      case ACTIVELY_LOOKING -> "Buscando activamente";
      case OPEN -> "Abierto a oportunidades";
      case UNAVAILABLE -> "No disponible";
      case UNSET -> null;
    };
  }
}
