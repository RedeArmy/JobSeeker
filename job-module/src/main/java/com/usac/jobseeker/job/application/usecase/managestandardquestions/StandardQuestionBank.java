package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.util.List;

/**
 * La bolsa completa para un operador y si puede cambiarla ahora (bandera `application-questions`,
 * ADR-0033), para que la pantalla no ofrezca lo que se va a rechazar.
 */
public record StandardQuestionBank(List<StandardQuestion> questions, boolean configurable) {

  public StandardQuestionBank {
    questions = List.copyOf(questions);
  }
}
