package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;

/** Puerto de salida de `recruiter_endorsements` (D22). */
public interface RecruiterEndorsementStorePort {

  /**
   * Toma un candado de transacción de quien avala: dos avales simultáneos de la misma persona se
   * ponen en fila y el tope exacto no se rebasa.
   */
  void lockEndorser(AccountId endorser);

  /** Los avales activos que ha dado. */
  long countActiveGivenBy(AccountId endorser);

  /** Crea el aval activo, o reactiva uno revocado. */
  void activate(AccountId endorser, AccountId endorsed, Instant now);

  /** `false` si no había un aval activo de esa persona a esa otra. */
  boolean revoke(AccountId endorser, AccountId endorsed, Instant now);
}
