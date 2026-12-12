package com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus;

import com.usac.jobseeker.common.domain.model.AccountId;

/** La verificación propia del reclutador, su insignia y lo que puede hacer para lograrla. */
public interface GetRecruiterVerificationStatusUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException si la cuenta no es
   *     reclutadora
   */
  RecruiterVerificationStatus execute(AccountId account);
}
