package com.usac.jobseeker.auth.application.usecase.dismisssurvey;

/** No volver a ofrecer la encuesta hasta el siguiente plazo. */
public interface DismissSurveyUseCase {
  void execute(DismissSurveyCommand command);
}
