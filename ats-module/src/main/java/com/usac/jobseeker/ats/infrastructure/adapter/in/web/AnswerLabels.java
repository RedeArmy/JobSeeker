package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.getapplication.ApplicationDetail;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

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
  record Shown(String prompt, String answer, String origin, UUID fileId) {

    Shown(String prompt, String answer, String origin) {
      this(prompt, answer, origin, null);
    }
  }

  static List<Shown> shown(List<ApplicationDetail.Answer> answers) {
    return answers.stream()
        .map(
            a ->
                new Shown(
                    a.prompt(),
                    answerText(a),
                    "AUTO_FILLED_FROM_PROFILE".equals(a.source())
                        ? "Del perfil"
                        : "Escrita por el candidato",
                    a.file() == null || a.file().erased() ? null : a.file().id()))
        .toList();
  }

  private static String answerText(ApplicationDetail.Answer a) {
    if (a.file() != null) {
      return fileName(a.file());
    }
    if (a.value().isEmpty()) {
      return "Sin respuesta";
    }
    return String.join(", ", a.value().stream().map(v -> label(a.field(), v)).toList());
  }

  // BR-DATA-05: tras anonimizar el archivo no existe, pero la respuesta sigue siendo suya.
  static String fileName(AnswerFileView file) {
    return file.erased() ? "Archivo eliminado por el titular" : file.name();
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
