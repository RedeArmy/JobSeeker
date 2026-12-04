package com.usac.jobseeker.ats.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Una pregunta de una solicitud con su respuesta en la misma fila (`data-model.md` §4.17): cada
 * pregunta es de un solo uso, para una sola postulación.
 *
 * @param answer los valores normalizados (un texto, `true`/`false`, un número, una o varias
 *     opciones); vacío mientras no responda o si dejó una opcional sin contestar
 */
public record FollowUpItem(
    String prompt,
    FollowUpQuestionType type,
    boolean required,
    List<String> options,
    List<String> answer,
    Instant answeredAt) {

  public FollowUpItem {
    Objects.requireNonNull(prompt, "prompt");
    Objects.requireNonNull(type, "type");
    options = options == null ? List.of() : List.copyOf(options);
    answer = answer == null ? List.of() : List.copyOf(answer);
  }

  public FollowUpItem answered(List<String> value, Instant at) {
    return new FollowUpItem(prompt, type, required, options, value, at);
  }
}
