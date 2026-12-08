package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Valida las respuestas de un formulario de postulación y decide su origen (TDD de ats y tracker
 * §10.6). Los errores se devuelven todos juntos y por posición, como los follow-ups.
 */
public final class ApplicationAnswers {

  /** Una respuesta prellenada que el candidato no confirmó (BR-APPQ-06). */
  public static final String NOT_CONFIRMED = "NOT_CONFIRMED";

  private ApplicationAnswers() {}

  /**
   * @param given por posición de la pregunta; las que faltan son respuestas vacías
   * @return una respuesta por pregunta, en orden, también las opcionales sin responder
   */
  public static List<ApplicationAnswer> answer(
      List<FormQuestion> questions, Map<Integer, GivenAnswer> given, Instant now) {
    Map<Integer, GivenAnswer> sent = given == null ? Map.of() : given;
    List<FieldViolation> violations = new ArrayList<>();
    if (sent.keySet().stream().anyMatch(k -> k == null || k < 0 || k >= questions.size())) {
      violations.add(new FieldViolation("answers", FormatRules.OUT_OF_RANGE));
    }
    List<ApplicationAnswer> answers = new ArrayList<>();
    for (FormQuestion question : questions) {
      String field = "answers[" + question.position() + "]";
      GivenAnswer one = sent.get(question.position());
      List<String> value =
          AnswerValues.normalized(
              field,
              question.type(),
              question.required(),
              question.options(),
              one == null ? null : one.value(),
              violations);
      // BR-APPQ-05 y 07: es del perfil solo si dice lo mismo que el perfil; si la editó, la
      // escribió él y no hace falta confirmarla.
      boolean fromProfile = question.isPrefilled() && value.equals(question.prefilled());
      if (fromProfile && (one == null || !one.confirmed())) {
        violations.add(new FieldViolation(field, NOT_CONFIRMED));
      }
      answers.add(
          new ApplicationAnswer(
              question,
              value,
              fromProfile ? AnswerSource.AUTO_FILLED_FROM_PROFILE : AnswerSource.CANDIDATE_PROVIDED,
              now));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return List.copyOf(answers);
  }
}
