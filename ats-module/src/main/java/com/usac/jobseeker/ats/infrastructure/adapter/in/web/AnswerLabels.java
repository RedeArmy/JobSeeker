package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.getapplication.ApplicationDetail;
import java.util.List;
import java.util.Locale;

/**
 * Las respuestas del formulario en pantalla (BR-APPQ-09). Los códigos de los catálogos se dicen con
 * las mismas palabras que el perfil del candidato (ProfileLabels de `cv`), como hace `tracker`.
 */
final class AnswerLabels {

  private static final Locale SPANISH = Locale.forLanguageTag("es");

  private AnswerLabels() {}

  /**
   * Una respuesta lista para pintar.
   *
   * @param origin «Del perfil» o «Escrita por el candidato»
   */
  record Shown(String prompt, String answer, String origin) {}

  static List<Shown> shown(List<ApplicationDetail.Answer> answers) {
    return answers.stream()
        .map(
            a ->
                new Shown(
                    a.prompt(),
                    a.value().isEmpty()
                        ? "Sin respuesta"
                        : String.join(
                            ", ", a.value().stream().map(v -> label(a.field(), v)).toList()),
                    "AUTO_FILLED_FROM_PROFILE".equals(a.source())
                        ? "Del perfil"
                        : "Escrita por el candidato"))
        .toList();
  }

  static String label(String field, String value) {
    if (field == null) {
      return switch (value) {
        case "true" -> "Sí";
        case "false" -> "No";
        default -> value;
      };
    }
    return switch (field) {
      case "ACADEMIC_LEVEL" ->
          switch (value) {
            case "SECONDARY" -> "Educación media";
            case "TECHNICAL" -> "Técnico";
            case "BACHELOR" -> "Licenciatura o grado";
            case "POSTGRAD_SPECIALIZATION" -> "Especialización o postgrado";
            case "MASTERS" -> "Maestría";
            case "DOCTORATE" -> "Doctorado";
            default -> value;
          };
      case "DESIRED_MODALITY" ->
          switch (value) {
            case "REMOTE" -> "Remoto";
            case "HYBRID" -> "Híbrido";
            case "ONSITE" -> "Presencial";
            default -> value;
          };
      case "PREFERRED_WORK_SCHEDULE" ->
          switch (value) {
            case "FULL_TIME" -> "Tiempo completo";
            case "PART_TIME" -> "Medio tiempo";
            case "WEEKENDS" -> "Fines de semana";
            default -> value;
          };
      case "COUNTRY_OF_RESIDENCE" -> Locale.of("", value).getDisplayCountry(SPANISH);
      case "LANGUAGE_PROFICIENCY" -> "NATIVE".equals(value) ? "Nativo" : value;
      default -> label(null, value);
    };
  }
}
