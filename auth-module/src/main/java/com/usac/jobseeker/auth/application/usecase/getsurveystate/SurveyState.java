package com.usac.jobseeker.auth.application.usecase.getsurveystate;

/** Si toca ofrecer la encuesta a una cuenta y, si no, por qué. */
public enum SurveyState {
  DUE,
  TOO_NEW,
  ANSWERED,
  /** No se ofrece, pero quien entra a la encuesta la puede contestar. */
  DISMISSED
}
