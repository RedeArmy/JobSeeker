package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Una solicitud de información adicional sobre una postulación (BR-FUP-01 a 05). Una o varias
 * preguntas son el mismo mecanismo (BR-FUP-02). Responder es voluntario y no toca la postulación
 * (BR-FUP-05): esta entidad nunca cambia el estado ni la etapa de `Application`.
 */
public record FollowUpRequest(
    UUID id,
    ApplicationId application,
    AccountId requestedBy,
    Status status,
    List<FollowUpItem> items,
    Instant createdAt,
    Instant respondedAt) {

  /** BR-FUP-04: pendiente hasta que el candidato responda. */
  public enum Status {
    PENDING,
    ANSWERED
  }

  public static final int MAX_ITEMS = 10;
  public static final int MAX_PROMPT = 500;
  public static final int MIN_OPTIONS = 2;
  public static final int MAX_OPTIONS = 10;
  public static final int MAX_OPTION = 100;
  public static final int MAX_TEXT_ANSWER = 2000;
  private static final String OPTIONS = ".options";
  private static final BigDecimal NUMBER_LIMIT = new BigDecimal("1000000000000");

  public FollowUpRequest {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(application, "application");
    Objects.requireNonNull(requestedBy, "requestedBy");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    items = List.copyOf(items);
  }

  /** Una pregunta tal como la escribe el reclutador. */
  public record ItemDraft(
      String prompt, FollowUpQuestionType type, Boolean required, List<String> options) {}

  /** Valida y crea la solicitud; los errores se devuelven todos juntos y por posición. */
  public static FollowUpRequest create(
      UUID id,
      ApplicationId application,
      AccountId requestedBy,
      List<ItemDraft> drafts,
      Instant now) {
    List<FieldViolation> violations = new ArrayList<>();
    if (drafts == null || drafts.isEmpty()) {
      throw invalid(List.of(new FieldViolation("items", FormatRules.REQUIRED)));
    }
    if (drafts.size() > MAX_ITEMS) {
      throw invalid(List.of(new FieldViolation("items", FormatRules.TOO_MANY)));
    }
    List<FollowUpItem> items = new ArrayList<>();
    for (int i = 0; i < drafts.size(); i++) {
      FollowUpItem item = item("items[" + i + "]", drafts.get(i), violations);
      if (item != null) {
        items.add(item);
      }
    }
    if (!violations.isEmpty()) {
      throw invalid(violations);
    }
    return new FollowUpRequest(id, application, requestedBy, Status.PENDING, items, now, null);
  }

  private static FollowUpItem item(String field, ItemDraft draft, List<FieldViolation> violations) {
    if (draft == null || draft.type() == null) {
      violations.add(new FieldViolation(field + ".type", FormatRules.REQUIRED));
      return null;
    }
    String prompt =
        FormatRules.multiLine(field + ".prompt", draft.prompt(), MAX_PROMPT, true, violations);
    List<String> options = options(field, draft, violations);
    return prompt == null
        ? null
        : new FollowUpItem(
            prompt, draft.type(), Boolean.TRUE.equals(draft.required()), options, null, null);
  }

  // Solo las de opción llevan opciones: al menos MIN_OPTIONS, sin repetir y de una línea.
  private static List<String> options(
      String field, ItemDraft draft, List<FieldViolation> violations) {
    List<String> raw = draft.options() == null ? List.of() : draft.options();
    if (!draft.type().hasOptions()) {
      if (!raw.isEmpty()) {
        violations.add(new FieldViolation(field + OPTIONS, "FIELD_NOT_FOR_TYPE"));
      }
      return List.of();
    }
    Set<String> kept = new LinkedHashSet<>();
    for (int j = 0; j < raw.size(); j++) {
      String option =
          FormatRules.singleLine(
              field + OPTIONS + "[" + j + "]", raw.get(j), MAX_OPTION, true, violations);
      if (option != null && !kept.add(option)) {
        violations.add(new FieldViolation(field + OPTIONS + "[" + j + "]", FormatRules.DUPLICATE));
      }
    }
    if (kept.size() < MIN_OPTIONS) {
      violations.add(new FieldViolation(field + OPTIONS, FormatRules.REQUIRED));
    } else if (kept.size() > MAX_OPTIONS) {
      violations.add(new FieldViolation(field + OPTIONS, FormatRules.TOO_MANY));
    }
    return List.copyOf(kept);
  }

  /**
   * El candidato responde una sola vez, todas las preguntas juntas (BR-FUP-04). Las obligatorias
   * deben tener respuesta; las demás pueden quedar vacías.
   *
   * @param answers por posición de la pregunta, los valores tal como llegan del formulario
   */
  public FollowUpRequest answer(Map<Integer, List<String>> answers, Instant now) {
    if (status != Status.PENDING) {
      throw new InvalidStateException();
    }
    List<FieldViolation> violations = new ArrayList<>();
    List<FollowUpItem> answered = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      FollowUpItem item = items.get(i);
      List<String> value =
          normalized(
              "answers[" + i + "]", item, answers == null ? null : answers.get(i), violations);
      answered.add(item.answered(value, value.isEmpty() ? null : now));
    }
    if (answers != null
        && answers.keySet().stream().anyMatch(k -> k == null || k < 0 || k >= items.size())) {
      violations.add(new FieldViolation("answers", FormatRules.OUT_OF_RANGE));
    }
    if (!violations.isEmpty()) {
      throw invalid(violations);
    }
    return new FollowUpRequest(
        id, application, requestedBy, Status.ANSWERED, answered, createdAt, now);
  }

  private static List<String> normalized(
      String field, FollowUpItem item, List<String> raw, List<FieldViolation> violations) {
    List<String> given =
        raw == null
            ? List.of()
            : raw.stream().filter(v -> v != null && !v.isBlank()).map(String::strip).toList();
    if (given.isEmpty()) {
      if (item.required()) {
        violations.add(new FieldViolation(field, FormatRules.REQUIRED));
      }
      return List.of();
    }
    return switch (item.type()) {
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
          given.size() == 1 && item.options().contains(given.get(0))
              ? List.of(given.get(0))
              : invalidValue(field, violations);
      case MULTIPLE_CHOICE ->
          item.options().containsAll(given)
              ? item.options().stream().filter(given::contains).toList()
              : invalidValue(field, violations);
    };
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

  private static ValidationFailedException invalid(List<FieldViolation> violations) {
    return new ValidationFailedException(violations);
  }
}
