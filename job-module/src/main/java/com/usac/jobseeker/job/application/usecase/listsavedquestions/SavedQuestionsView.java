package com.usac.jobseeker.job.application.usecase.listsavedquestions;

import com.usac.jobseeker.job.domain.model.SavedQuestion;
import java.util.List;

/**
 * La bolsa de guardadas que ve un reclutador (BR-APPQ-12).
 *
 * @param company si es la bolsa de su empresa; si no, la personal
 * @param configurable si puede cambiarla ahora (bandera `application-questions`, ADR-0033)
 * @param full si llegó al máximo y ya no admite más
 */
public record SavedQuestionsView(
    List<SavedQuestion> questions, boolean company, boolean configurable, boolean full) {

  public SavedQuestionsView {
    questions = List.copyOf(questions);
  }
}
