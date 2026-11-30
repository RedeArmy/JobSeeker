package com.usac.jobseeker.auth.application.usecase.getsuccessionplan;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de entrada interno: lo usa `job` al traspasar y al crear una vacante. */
public interface GetSuccessionPlanUseCase {

  SuccessionPlan execute(AccountId account);

  /** Si `backup` puede recibir vacantes de la empresa `companyId` ahora (BR-ACCT-13). */
  boolean canReceive(AccountId backup, java.util.UUID companyId);
}
