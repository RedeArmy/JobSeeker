package com.usac.jobseeker.job.application.usecase.erasesavedjobsearches;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Borra las búsquedas guardadas de una cuenta anonimizada (BR-DATA-05). */
public interface EraseSavedJobSearchesUseCase {

  void execute(AccountId account);
}
