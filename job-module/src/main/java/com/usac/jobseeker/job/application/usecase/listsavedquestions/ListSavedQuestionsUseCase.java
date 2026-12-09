package com.usac.jobseeker.job.application.usecase.listsavedquestions;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Las preguntas guardadas de la bolsa que hoy ve el reclutador (BR-APPQ-12). */
public interface ListSavedQuestionsUseCase {

  SavedQuestionsView execute(AccountId recruiter);
}
