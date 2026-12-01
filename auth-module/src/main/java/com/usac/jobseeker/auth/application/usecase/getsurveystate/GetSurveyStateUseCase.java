package com.usac.jobseeker.auth.application.usecase.getsurveystate;

public interface GetSurveyStateUseCase {
  SurveyState execute(GetSurveyStateQuery query);
}
