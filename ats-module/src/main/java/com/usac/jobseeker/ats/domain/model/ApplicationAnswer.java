package com.usac.jobseeker.ats.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * La respuesta a una pregunta del formulario, con la pregunta tal como se hizo (BR-APPQ-13): si la
 * vacante la cambia o la borra después, la respuesta conserva lo que el candidato vio. Nunca decide
 * nada sobre la postulación (BR-APPQ-08).
 *
 * @param value los valores normalizados; vacío si una opcional quedó sin responder o tras
 *     anonimizar (BR-DATA-05)
 */
public record ApplicationAnswer(
    FormQuestion question, List<String> value, AnswerSource source, Instant answeredAt) {

  public ApplicationAnswer {
    Objects.requireNonNull(question, "question");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(answeredAt, "answeredAt");
    value = value == null ? List.of() : List.copyOf(value);
  }
}
