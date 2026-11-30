package com.usac.jobseeker.auth.application.usecase.leavecompany;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de entrada: el reclutador declara que deja su empresa (BR-ACCT-14). */
public interface LeaveCompanyUseCase {

  void execute(AccountId account);
}
