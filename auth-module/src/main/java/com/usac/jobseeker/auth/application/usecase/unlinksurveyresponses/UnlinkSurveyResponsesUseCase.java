package com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses;

/** Al anonimizar una cuenta, sus respuestas dejan de apuntar a ella (BR-DATA-05). */
public interface UnlinkSurveyResponsesUseCase {
  void execute(UnlinkSurveyResponsesCommand command);
}
