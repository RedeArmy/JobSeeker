package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Normaliza la respuesta a una pregunta según su tipo. La comparten los follow-ups (BR-FUP-04) y el
 * formulario de postulación (BR-APPQ-02, TDD de ats y tracker §10.6), así que una respuesta vale lo
 * mismo en los dos. La forma es la del prellenado de `job`: un texto, `true`/`false`, un número sin
 * ceros sobrantes o las opciones en su orden; vacía si no se respondió.
 */
public final class AnswerValues {

  public static final int MAX_TEXT_ANSWER = 2000;
  private static final BigDecimal NUMBER_LIMIT = new BigDecimal("1000000000000");

  private AnswerValues() {}

  /**
   * @param raw los valores tal como llegan del formulario
   * @param violations donde se añade lo que no vale, con `field` como nombre
   */
  public static List<String> normalized(
      String field,
      QuestionType type,
      boolean required,
      List<String> options,
      List<String> raw,
      List<FieldViolation> violations) {
    List<String> given =
        raw == null
            ? List.of()
            : raw.stream().filter(v -> v != null && !v.isBlank()).map(String::strip).toList();
    if (given.isEmpty()) {
      if (required) {
        violations.add(new FieldViolation(field, FormatRules.REQUIRED));
      }
      return List.of();
    }
    return switch (type) {
      case TEXT -> {
        String text = FormatRules.multiLine(field, given.get(0), MAX_TEXT_ANSWER, true, violations);
        yield given.size() == 1 && text != null ? List.of(text) : invalidValue(field, violations);
      }
      case YES_NO ->
          given.size() == 1 && ("true".equals(given.get(0)) || "false".equals(given.get(0)))
              ? List.of(given.get(0))
              : invalidValue(field, violations);
      case NUMBER -> number(field, given, violations);
      case SINGLE_CHOICE ->
          given.size() == 1 && options.contains(given.get(0))
              ? List.of(given.get(0))
              : invalidValue(field, violations);
      case MULTIPLE_CHOICE ->
          options.containsAll(given)
              ? options.stream().filter(given::contains).toList()
              : invalidValue(field, violations);
      case FILE_UPLOAD -> fileId(field, given, violations);
    };
  }

  // El valor de un archivo es el identificador de lo que subió: uno solo y en su forma canónica,
  // para que dos escrituras del mismo identificador sean la misma respuesta. Que exista y sea suyo
  // lo comprueba el caso de uso, que es quien ve el almacén.
  private static List<String> fileId(
      String field, List<String> given, List<FieldViolation> violations) {
    try {
      return given.size() == 1
          ? List.of(UUID.fromString(given.get(0)).toString())
          : invalidValue(field, violations);
    } catch (IllegalArgumentException _) {
      return invalidValue(field, violations);
    }
  }

  private static List<String> number(
      String field, List<String> given, List<FieldViolation> violations) {
    try {
      BigDecimal value = new BigDecimal(given.get(0));
      if (given.size() != 1 || value.abs().compareTo(NUMBER_LIMIT) >= 0) {
        return invalidValue(field, violations);
      }
      return List.of(value.stripTrailingZeros().toPlainString());
    } catch (NumberFormatException _) {
      return invalidValue(field, violations);
    }
  }

  private static List<String> invalidValue(String field, List<FieldViolation> violations) {
    violations.add(new FieldViolation(field, "INVALID_VALUE"));
    return List.of();
  }
}
