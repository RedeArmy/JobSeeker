package com.usac.jobseeker.ats.application.usecase.erasesavedcandidates;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Borra los guardados de una cuenta anonimizada, los suyos y los de ella (BR-DATA-05). */
public interface EraseSavedCandidatesUseCase {

  void execute(AccountId account);
}
