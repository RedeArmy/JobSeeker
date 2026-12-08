package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedForm;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** El formulario de postulación en la API (TDD de ats y tracker §10.6). */
public interface ApplicationFormContract {

  /**
   * @param fingerprint se repite al enviar; si el formulario cambió, el envío da `409`
   */
  @Schema(name = "ApplicationForm")
  record Form(String fingerprint, List<Question> questions) {

    static Form of(ApplicationForm form) {
      return new Form(
          form.fingerprint(),
          form.questions().stream()
              .map(
                  q ->
                      new Question(
                          q.position(),
                          q.type(),
                          q.prompt(),
                          q.required(),
                          q.options(),
                          q.field(),
                          q.fieldParameter(),
                          q.prefilled()))
              .toList());
    }
  }

  /**
   * @param prefilled lo que el perfil ya responde; si se envía igual, hay que confirmarlo
   */
  @Schema(name = "ApplicationFormQuestion")
  record Question(
      int position,
      String type,
      String prompt,
      boolean required,
      List<String> options,
      String field,
      String fieldParameter,
      List<String> prefilled) {}

  /** El cuerpo del envío; se omite en una vacante sin preguntas. */
  @Schema(name = "ApplicationFormAnswers")
  record Submitted(String fingerprint, List<Answer> answers) {

    SubmittedForm toForm() {
      Map<Integer, SubmittedForm.Answer> byPosition = new HashMap<>();
      List<Answer> sent = answers == null ? List.of() : answers;
      for (int i = 0; i < sent.size(); i++) {
        Answer answer = sent.get(i);
        if (answer == null || answer.position() == null) {
          throw invalid("answers[" + i + "].position", FormatRules.REQUIRED);
        }
        if (byPosition.put(
                answer.position(),
                new SubmittedForm.Answer(answer.values(), Boolean.TRUE.equals(answer.confirmed())))
            != null) {
          throw invalid("answers[" + i + "].position", FormatRules.DUPLICATE);
        }
      }
      return new SubmittedForm(fingerprint, byPosition);
    }

    private static ValidationFailedException invalid(String field, String code) {
      return new ValidationFailedException(List.of(new FieldViolation(field, code)));
    }
  }

  /**
   * @param confirmed obligatorio en una respuesta igual a la prellenada (BR-APPQ-06)
   */
  @Schema(name = "ApplicationFormAnswer")
  record Answer(Integer position, List<String> values, Boolean confirmed) {}
}
