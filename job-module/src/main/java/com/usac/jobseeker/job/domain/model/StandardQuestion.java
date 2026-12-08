package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Una pregunta de la bolsa estándar que mantiene la plataforma (BR-APPQ-10): nace de la semilla de
 * las migraciones o la escribe un operador. Retirarla la saca de la bolsa sin borrarla, porque las
 * vacantes que la copiaron recuerdan su origen (BR-APPQ-11).
 *
 * @param key clave estable; la semilla la usa para no pisar lo que editó un operador
 * @param version para el *compare-and-set* de los operadores
 */
public record StandardQuestion(
    UUID id, String key, Content content, boolean active, Source source, long version) {

  /** De dónde salió: la semilla del repositorio o un operador. */
  public enum Source {
    SEED,
    OPERATOR
  }

  public StandardQuestion {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(content, "content");
    Objects.requireNonNull(source, "source");
  }

  /** La pregunta en sí, validada con las mismas reglas que una de vacante (BR-APPQ-01 y 14). */
  public record Content(
      QuestionCategory category,
      QuestionType type,
      String prompt,
      List<String> options,
      ProfileField field) {

    public Content {
      Objects.requireNonNull(category, "category");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(prompt, "prompt");
      options = options == null ? List.of() : List.copyOf(options);
    }

    /** Valida lo que escribe un operador; falla una sola vez con todas las violaciones. */
    public static Content of(StandardQuestionDraft d) {
      List<FieldViolation> violations = new ArrayList<>();
      if (d == null) {
        throw new ValidationFailedException(
            List.of(new FieldViolation("type", FormatRules.REQUIRED)));
      }
      if (d.category() == null) {
        violations.add(new FieldViolation("category", FormatRules.REQUIRED));
      }
      String prompt =
          FormatRules.multiLine(
              "prompt", d.prompt(), ApplicationQuestions.MAX_PROMPT, true, violations);
      // Las mismas reglas de tipo y opciones que una pregunta de vacante, por el mismo camino.
      var asQuestion =
          new ApplicationQuestionDraft(
              d.type(), d.prompt(), null, d.options(), d.field(), null, null);
      QuestionType type = ApplicationQuestions.type("", asQuestion, violations);
      List<String> options =
          type == null ? List.of() : ApplicationQuestions.options("", asQuestion, type, violations);
      if (!violations.isEmpty()) {
        throw new ValidationFailedException(
            violations.stream()
                .map(v -> new FieldViolation(v.field().replaceFirst("^\\.", ""), v.code()))
                .toList());
      }
      return new Content(d.category(), type, prompt, options, d.field());
    }

    /**
     * La copia para una vacante (BR-APPQ-11): el reclutador decide si es obligatoria y completa lo
     * que pida el campo (la habilidad, el idioma o el país); la copia recuerda de dónde vino.
     */
    public ApplicationQuestionDraft copy(UUID from, Boolean required, String fieldParameter) {
      return new ApplicationQuestionDraft(
          field == null ? type : null,
          prompt,
          required,
          options.isEmpty() ? null : options,
          field,
          fieldParameter,
          null,
          QuestionOrigin.STANDARD,
          from);
    }
  }
}
