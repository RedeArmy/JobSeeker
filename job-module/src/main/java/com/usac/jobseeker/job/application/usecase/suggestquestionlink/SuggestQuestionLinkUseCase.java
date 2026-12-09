package com.usac.jobseeker.job.application.usecase.suggestquestionlink;

/** Sugiere a qué campo del perfil vincular una pregunta (BR-APPQ-04). */
public interface SuggestQuestionLinkUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException sin la bandera
   *     `application-questions`, como el resto de la configuración
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException con un texto vacío o
   *     demasiado largo
   */
  QuestionLinkSuggestions execute(SuggestQuestionLinkCommand command);
}
