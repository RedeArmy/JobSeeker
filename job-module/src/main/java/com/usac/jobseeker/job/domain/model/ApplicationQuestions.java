package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * El formulario de postulación de una vacante, validado como un todo antes de guardarse (BR-APPQ-01
 * a 03 y 14). Los límites son los de las solicitudes de información adicional de `ats`, para que el
 * candidato encuentre las mismas reglas en los dos formularios (TDD de job §10.9).
 */
public final class ApplicationQuestions {

  private static final String TYPE_SUFFIX = ".type";

  public static final int MAX = 20;
  public static final int MAX_PROMPT = 500;
  public static final int MIN_OPTIONS = 2;
  public static final int MAX_OPTIONS = 10;
  public static final int MAX_OPTION = 100;
  public static final int MAX_SKILL = 100;

  static final String FIELD_NOT_FOR_TYPE = "FIELD_NOT_FOR_TYPE";
  static final String TYPE_NOT_FOR_FIELD = "TYPE_NOT_FOR_FIELD";
  private static final String OPTIONS_SUFFIX = ".options";
  private static final String PARAMETER_SUFFIX = ".fieldParameter";

  private ApplicationQuestions() {}

  /**
   * Valida una pregunta suelta, sin su origen, con las mismas reglas que dentro de una vacante; las
   * violaciones se nombran por su parte (`prompt`, `options`…), sin la posición.
   */
  public static ApplicationQuestion single(ApplicationQuestionDraft d) {
    ApplicationQuestionDraft bare =
        d == null
            ? null
            : new ApplicationQuestionDraft(
                d.type(),
                d.prompt(),
                d.required(),
                d.options(),
                d.field(),
                d.fieldParameter(),
                d.mappingSource());
    try {
      return of(Collections.singletonList(bare)).getFirst();
    } catch (ValidationFailedException e) {
      throw new ValidationFailedException(
          e.violations().stream()
              .map(
                  v ->
                      new FieldViolation(
                          v.field().replaceFirst("^questions\\[0\\]\\.?", ""), v.code()))
              .map(v -> v.field().isEmpty() ? new FieldViolation("question", v.code()) : v)
              .toList());
    }
  }

  /**
   * Valida cada pregunta y el conjunto; falla una sola vez con todas las violaciones. Que el origen
   * exista lo comprueba el caso de uso, que conoce las bolsas: aquí solo que venga completo.
   */
  public static List<ApplicationQuestion> of(List<ApplicationQuestionDraft> drafts) {
    List<ApplicationQuestionDraft> input = drafts == null ? List.of() : drafts;
    if (input.size() > MAX) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("questions", FormatRules.TOO_MANY)));
    }
    List<FieldViolation> violations = new ArrayList<>();
    List<ApplicationQuestion> clean = new ArrayList<>();
    Set<String> prompts = new HashSet<>();
    Set<String> links = new HashSet<>();
    for (int i = 0; i < input.size(); i++) {
      String field = "questions[" + i + "]";
      ApplicationQuestion built = build(field, input.get(i), violations);
      if (built == null) {
        continue;
      }
      // La misma pregunta dos veces, o dos preguntas por el mismo dato del perfil, solo
      // confundirían al candidato: la segunda se respondería igual que la primera.
      if (!prompts.add(FormatRules.sameKey(built.prompt()))) {
        violations.add(new FieldViolation(field + ".prompt", FormatRules.DUPLICATE));
      }
      if (built.linked() && !links.add(linkKey(built))) {
        violations.add(new FieldViolation(field + ".field", FormatRules.DUPLICATE));
      }
      clean.add(built);
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return List.copyOf(clean);
  }

  private static String linkKey(ApplicationQuestion q) {
    String parameter = q.fieldParameter() == null ? "" : FormatRules.sameKey(q.fieldParameter());
    return q.field().name() + ":" + parameter;
  }

  // Sin campo no hay vínculo y por tanto tampoco origen; con campo, a mano si no se dijo otro.
  private static MappingSource mappingSource(ApplicationQuestionDraft d) {
    if (d.field() == null) {
      return null;
    }
    return d.mappingSource() == null ? MappingSource.MANUAL : d.mappingSource();
  }

  private static ApplicationQuestion build(
      String field, ApplicationQuestionDraft d, List<FieldViolation> violations) {
    if (d == null) {
      violations.add(new FieldViolation(field + TYPE_SUFFIX, FormatRules.REQUIRED));
      return null;
    }
    int before = violations.size();
    String prompt =
        FormatRules.multiLine(field + ".prompt", d.prompt(), MAX_PROMPT, true, violations);
    QuestionType type = type(field, d, violations);
    List<String> options = type == null ? List.of() : options(field, d, type, violations);
    String parameter = parameter(field, d, violations);
    if (d.field() == null && d.mappingSource() != null) {
      violations.add(new FieldViolation(field + ".mappingSource", FIELD_NOT_FOR_TYPE));
    }
    if ((d.origin() == null) != (d.originId() == null)) {
      violations.add(new FieldViolation(field + ".originId", FormatRules.REQUIRED));
    }
    if (violations.size() != before) {
      return null;
    }
    MappingSource source = mappingSource(d);
    return new ApplicationQuestion(
        type,
        prompt,
        Boolean.TRUE.equals(d.required()),
        options,
        d.field(),
        parameter,
        source,
        d.origin(),
        d.originId());
  }

  // BR-APPQ-14: vinculada, el tipo lo fija el campo; uno distinto es un error del cliente.
  static QuestionType type(
      String field, ApplicationQuestionDraft d, List<FieldViolation> violations) {
    if (d.field() == null) {
      if (d.type() == null) {
        violations.add(new FieldViolation(field + TYPE_SUFFIX, FormatRules.REQUIRED));
      }
      return d.type();
    }
    if (d.type() != null && d.type() != d.field().answerType()) {
      violations.add(new FieldViolation(field + TYPE_SUFFIX, TYPE_NOT_FOR_FIELD));
      return null;
    }
    return d.field().answerType();
  }

  // Solo las de opción sin vínculo llevan opciones propias: de 2 a 10, distintas y de una línea.
  static List<String> options(
      String field,
      ApplicationQuestionDraft d,
      QuestionType type,
      List<FieldViolation> violations) {
    List<String> raw = d.options() == null ? List.of() : d.options();
    if (!type.hasOptions() || d.field() != null) {
      if (!raw.isEmpty()) {
        violations.add(new FieldViolation(field + OPTIONS_SUFFIX, FIELD_NOT_FOR_TYPE));
      }
      return List.of();
    }
    Set<String> kept = new LinkedHashSet<>();
    Set<String> keys = new HashSet<>();
    for (int j = 0; j < raw.size(); j++) {
      String name = field + OPTIONS_SUFFIX + "[" + j + "]";
      String option = FormatRules.singleLine(name, raw.get(j), MAX_OPTION, true, violations);
      if (option != null) {
        if (keys.add(FormatRules.sameKey(option))) {
          kept.add(option);
        } else {
          violations.add(new FieldViolation(name, FormatRules.DUPLICATE));
        }
      }
    }
    if (kept.size() < MIN_OPTIONS) {
      violations.add(new FieldViolation(field + OPTIONS_SUFFIX, FormatRules.REQUIRED));
    } else if (kept.size() > MAX_OPTIONS) {
      violations.add(new FieldViolation(field + OPTIONS_SUFFIX, FormatRules.TOO_MANY));
    }
    return List.copyOf(kept);
  }

  // El campo solo no dice qué habilidad, idioma o país: el reclutador lo completa.
  private static String parameter(
      String field, ApplicationQuestionDraft d, List<FieldViolation> violations) {
    String raw = d.fieldParameter();
    ProfileField.Parameter wanted =
        d.field() == null ? ProfileField.Parameter.NONE : d.field().parameter();
    String name = field + PARAMETER_SUFFIX;
    return switch (wanted) {
      case NONE -> {
        if (raw != null && !raw.isBlank()) {
          violations.add(new FieldViolation(name, FIELD_NOT_FOR_TYPE));
        }
        yield null;
      }
      case SKILL -> FormatRules.singleLine(name, raw, MAX_SKILL, true, violations);
      case LANGUAGE -> FormatRules.language(name, raw, violations);
      case COUNTRY -> FormatRules.country(name, raw, true, violations);
    };
  }
}
