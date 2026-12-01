package com.usac.jobseeker.auth.application.usecase.submitsurvey;

/** Contestar la encuesta SUS y NPS (REQ-P-07). */
public interface SubmitSurveyUseCase {
  void execute(SubmitSurveyCommand command);
}
