package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.ui.Model;

/** Los rechazos de la gestión de vacantes, en frases que digan qué arreglar. */
final class JobMessages {

  private static final Pattern REQUIREMENT = Pattern.compile("^requirements\\[\\d+](?:\\.\\w+)?$");
  private static final Pattern RULE =
      Pattern.compile("^rules(?:\\[\\d+])?(?:\\.\\w+)?(?:\\[\\d+])?$");

  private static final Pattern QUESTION_FIELD =
      Pattern.compile("^questions(?:\\[\\d+])?(?:\\.(\\w+))?(?:\\[\\d+])?$");

  /** Lo que se dice cuando el formulario trae un valor que no se puede leer. */
  static final List<String> UNREADABLE_FORM = List.of("Revisa los valores del formulario.");

  /** Lo que se dice cuando otra persona cambió la vacante mientras esta página estaba abierta. */
  static final List<String> STALE_POSTING =
      List.of("La vacante cambió desde que la abriste. Recarga la página y repite tu cambio.");

  private static final String ERRORS_FRAGMENT = "job/manage :: errors";

  private static final String OPTIONS = "options";
  private static final String TOO_MANY = "TOO_MANY";
  private static final String FIELD_NOT_FOR_TYPE = "FIELD_NOT_FOR_TYPE";
  private static final String INVALID = "no es válido.";
  private static final String NEEDED_TO_PUBLISH = "REQUIRED_TO_PUBLISH";
  private static final String REPEATED = "DUPLICATE";
  private static final String SEARCH_TEXT = "q";
  private static final String STANDARD_ID = "standardId";
  private static final String SAVED_BANK = "question";
  // BR-APPQ-11: la pregunta de la bolsa que se quiso copiar ya no se ofrece.
  private static final String NOT_IN_BANK =
      "Esa pregunta ya no está en la bolsa. Recarga la página y elige otra.";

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
          "REQUIRED",
          "es obligatorio.",
          "TOO_LONG",
          "es demasiado largo.",
          TOO_MANY,
          "tiene demasiados elementos.",
          "OUT_OF_RANGE",
          "está fuera del rango permitido.",
          "INVALID_CHARACTERS",
          "contiene caracteres que no se permiten.",
          "INVALID_COUNTRY",
          "no es un código de país válido (por ejemplo GT).",
          "INVALID_LANGUAGE",
          "no es un código de idioma válido (por ejemplo es).",
          "INVALID_CURRENCY",
          "no es una moneda válida (por ejemplo USD).",
          "RANGE_INVERTED",
          "no puede ser menor que el mínimo.",
          "TOO_MANY_DECIMALS",
          "admite como mucho dos decimales.");

  private JobMessages() {}

  static List<String> describe(List<FieldViolation> violations) {
    return violations.stream().map(JobMessages::one).distinct().toList();
  }

  /** Una pregunta de la bolsa estándar rechazada, dicha por la parte que falla (BR-APPQ-10). */
  static List<String> standardQuestion(List<FieldViolation> violations) {
    return violations.stream().map(v -> question(v.field(), v.code())).distinct().toList();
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

  // BR-APPQ-01 a 03 y 14: el formulario de postulación, dicho por la parte de la pregunta que
  // falla.
  private static String question(String part, String code) {
    boolean options = OPTIONS.equals(part);
    return switch (code) {
      case REPEATED ->
          options
              ? "Una pregunta repite una opción."
              : "Esa pregunta ya está en el formulario, o ya hay otra que se prellena con el mismo"
                  + " dato.";
      case "TYPE_NOT_FOR_FIELD" ->
          "Una pregunta que se prellena desde el perfil toma el tipo de ese dato.";
      case FIELD_NOT_FOR_TYPE ->
          options
              ? "Solo las preguntas de opción sin vínculo llevan opciones propias."
              : "La pregunta trae un dato que no corresponde a su tipo o al dato del perfil.";
      case TOO_MANY, "REQUIRED" -> sizeOf(part, code);
      case "UNKNOWN" -> NOT_IN_BANK;
      default -> questionPart(part) + " " + RULES.getOrDefault(code, INVALID);
    };
  }

  // Falta o sobra algo: opciones de una pregunta, preguntas de la vacante o una parte concreta.
  private static String sizeOf(String part, String code) {
    if (OPTIONS.equals(part)) {
      return "Una pregunta de opción lleva de 2 a 10 opciones distintas, una por línea.";
    }
    if (part == null && TOO_MANY.equals(code)) {
      return "Una vacante admite como mucho 20 preguntas.";
    }
    return questionPart(part) + " " + RULES.getOrDefault(code, INVALID);
  }

  private static String questionPart(String part) {
    return switch (part == null ? "" : part) {
      case "prompt" -> "El texto de la pregunta";
      case "category" -> "Elegir la categoría";
      case "type" -> "El tipo de la pregunta";
      case OPTIONS -> "Una opción";
      case "fieldParameter" -> "Lo que completa el dato del perfil (habilidad, idioma o país)";
      default -> "La pregunta";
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
          : "El requisito " + RULES.getOrDefault(v.code(), INVALID);
    }
    if (RULE.matcher(v.field()).matches()) {
      return switch (v.code()) {
        case REPEATED -> "Esa regla ya está en la lista (solo una por tipo, o por idioma).";
        case TOO_MANY -> "Una vacante admite como mucho 20 reglas.";
        case FIELD_NOT_FOR_TYPE -> "La regla trae un dato que no corresponde a su tipo.";
        default -> "La regla " + RULES.getOrDefault(v.code(), "no es válida.");
      };
    }
    var question = QUESTION_FIELD.matcher(v.field());
    if (question.matches()) {
      return question(question.group(1), v.code());
    }
    // BR-APPQ-12: la bolsa de guardadas tiene un máximo.
    if (SAVED_BANK.equals(v.field()) && TOO_MANY.equals(v.code())) {
      return "La bolsa de preguntas guardadas está llena. Quita alguna para guardar otra.";
    }
    if (STANDARD_ID.equals(v.field())) {
      return NOT_IN_BANK;
    }
    if (SEARCH_TEXT.equals(v.field())) {
      return "La búsqueda es demasiado larga o tiene caracteres que no se permiten.";
    }
    return FIELDS.getOrDefault(v.field(), "El dato") + " " + RULES.getOrDefault(v.code(), INVALID);
  }

  /**
   * Los avisos de un rechazo en la zona de errores de la página: solo se reemplaza esa zona, para
   * no perder lo que la persona había escrito.
   */
  static String rejected(Model model, List<String> messages) {
    model.addAttribute("errors", messages);
    return ERRORS_FRAGMENT;
  }
}
