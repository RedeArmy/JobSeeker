package com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers;

import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import java.util.List;

/**
 * Una respuesta del candidato con la pregunta tal como se le hizo (BR-APPQ-13).
 *
 * @param source `CANDIDATE_PROVIDED` o `AUTO_FILLED_FROM_PROFILE`
 */
public record MyApplicationAnswer(
    int position, String type, String prompt, String field, List<String> value, String source) {

  public MyApplicationAnswer {
    value = List.copyOf(value);
  }

  static MyApplicationAnswer of(ApplicationAnswer answer) {
    return new MyApplicationAnswer(
        answer.question().position(),
        answer.question().type().name(),
        answer.question().prompt(),
        answer.question().field(),
        answer.value(),
        answer.source().name());
  }
}
