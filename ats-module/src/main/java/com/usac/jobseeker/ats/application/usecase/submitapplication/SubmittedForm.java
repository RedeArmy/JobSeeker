package com.usac.jobseeker.ats.application.usecase.submitapplication;

import java.util.List;
import java.util.Map;

/**
 * Lo que el candidato envía del formulario de postulación.
 *
 * @param fingerprint la huella del formulario que vio (BR-APPQ-13)
 * @param answers por posición de la pregunta
 */
public record SubmittedForm(String fingerprint, Map<Integer, Answer> answers) {

  public SubmittedForm {
    answers = answers == null ? Map.of() : Map.copyOf(answers);
  }

  /**
   * Una respuesta tal como llega.
   *
   * @param confirmed marcó «Confirmo» en una respuesta prellenada (BR-APPQ-06)
   */
  public record Answer(List<String> values, boolean confirmed) {

    public Answer {
      values = values == null ? List.of() : List.copyOf(values);
    }
  }
}
