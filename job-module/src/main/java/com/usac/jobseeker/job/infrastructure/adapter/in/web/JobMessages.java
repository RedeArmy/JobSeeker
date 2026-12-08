package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Los rechazos de la gestión de vacantes, en frases que digan qué arreglar. */
final class JobMessages {

  private static final Pattern REQUIREMENT = Pattern.compile("^requirements\\[\\d+](?:\\.\\w+)?$");
  private static final Pattern RULE =
      Pattern.compile("^rules(?:\\[\\d+])?(?:\\.\\w+)?(?:\\[\\d+])?$");

  private static final String NEEDED_TO_PUBLISH = "REQUIRED_TO_PUBLISH";
  private static final String REPEATED = "DUPLICATE";
  private static final String SEARCH_TEXT = "q";

  private static final Map<String, String> FIELDS =
      Map.of(
          "title", "El título",
          "description", "La descripción",
          "modality", "La modalidad",
          "country", "El país",
          "salaryMin", "El salario mínimo",
          "salaryMax", "El salario máximo",
          "salaryCurrency", "La moneda del salario",
          "salaryPeriod", "El periodo del salario",
          "requirements", "La lista de requisitos");

  private static final Map<String, String> RULES =
      Map.of(
          "REQUIRED", "es obligatorio.",
          "TOO_LONG", "es demasiado largo.",
          "TOO_MANY", "tiene demasiados elementos.",
          "OUT_OF_RANGE", "está fuera del rango permitido.",
          "INVALID_CHARACTERS", "contiene caracteres que no se permiten.",
          "INVALID_COUNTRY", "no es un código de país válido (por ejemplo GT).",
          "INVALID_LANGUAGE", "no es un código de idioma válido (por ejemplo es).",
          "INVALID_CURRENCY", "no es una moneda válida (por ejemplo USD).",
          "RANGE_INVERTED", "no puede ser menor que el mínimo.",
          "TOO_MANY_DECIMALS", "admite como mucho dos decimales.");

  private JobMessages() {}

  static List<String> describe(List<FieldViolation> violations) {
    return violations.stream().map(JobMessages::one).distinct().toList();
  }

  /** BR-JOB-22: por qué no se puede publicar, sin dar a entender que reintentar lo arregla. */
  static String denied(PublishingDeniedException.Reason reason) {
    return switch (reason) {
      case NOT_VERIFIED ->
          "Alcanzaste el máximo de vacantes publicadas de una cuenta sin verificar. Cierra una o"
              + " espera a que el equipo de la plataforma verifique tu cuenta.";
      case SUSPENDED -> "Tu cuenta de reclutador está suspendida: no puede publicar.";
      case QUOTA_EXCEEDED ->
          "Alcanzaste el máximo de vacantes publicadas. Cierra una para publicar otra.";
    };
  }

  private static String one(FieldViolation v) {
    // BR-JOB-02: sin una habilidad o una formación no se puede calcular la compatibilidad.
    if (NEEDED_TO_PUBLISH.equals(v.code())) {
      return "Una vacante publicada necesita al menos una habilidad o un nivel de formación.";
    }
    if (REQUIREMENT.matcher(v.field()).matches()) {
      return REPEATED.equals(v.code())
          ? "Ese requisito ya está en la lista."
          : "El requisito " + RULES.getOrDefault(v.code(), "no es válido.");
    }
    if (RULE.matcher(v.field()).matches()) {
      return switch (v.code()) {
        case REPEATED -> "Esa regla ya está en la lista (solo una por tipo, o por idioma).";
        case "TOO_MANY" -> "Una vacante admite como mucho 20 reglas.";
        case "FIELD_NOT_FOR_TYPE" -> "La regla trae un dato que no corresponde a su tipo.";
        default -> "La regla " + RULES.getOrDefault(v.code(), "no es válida.");
      };
    }
    if (SEARCH_TEXT.equals(v.field())) {
      return "La búsqueda es demasiado larga o tiene caracteres que no se permiten.";
    }
    return FIELDS.getOrDefault(v.field(), "El dato")
        + " "
        + RULES.getOrDefault(v.code(), "no es válido.");
  }
}
