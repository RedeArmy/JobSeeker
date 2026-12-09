package com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Al anonimizar una cuenta se borran sus preguntas guardadas personales (BR-DATA-05, BR-APPQ-12):
 * el texto es suyo y puede tener datos. Las de una empresa se quedan con la empresa.
 */
public interface ErasePersonalSavedQuestionsUseCase {

  void execute(AccountId account);
}
