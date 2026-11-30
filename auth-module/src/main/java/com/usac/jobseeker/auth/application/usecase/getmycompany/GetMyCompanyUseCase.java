package com.usac.jobseeker.auth.application.usecase.getmycompany;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de entrada: la empresa, el respaldo y las solicitudes del reclutador que llama. */
public interface GetMyCompanyUseCase {

  MyCompany execute(AccountId account);
}
