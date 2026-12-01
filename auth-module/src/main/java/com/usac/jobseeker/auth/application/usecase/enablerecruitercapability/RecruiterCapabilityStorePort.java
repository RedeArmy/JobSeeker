package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;

/** La escritura de la capacidad en `accounts`. */
public interface RecruiterCapabilityStorePort {

  /**
   * Habilita la capacidad si la cuenta está activa y no la tenía; en una sola sentencia, para que
   * dos peticiones a la vez no la concedan dos veces.
   *
   * @return si esta llamada la concedió
   */
  boolean enableRecruiter(AccountId account, Instant now);
}
