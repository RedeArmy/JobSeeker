package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * La API de administración de Clavaris, solo para borrar (ADR-0013: una Secret Key con
 * `platform:accounts:delete`). La implementa `app`, que custodia la credencial.
 */
public interface IdentityErasurePort {

  Outcome erase(AccountId account);

  /** Lo que respondió Clavaris. */
  enum Outcome {
    /** 2xx: la identidad ya no existe. */
    ERASED,
    /**
     * 403: ajena, inexistente **o ya borrada**, sin distinguir (ADR-0047 de Clavaris). No es un
     * éxito (D4): se reintenta hasta que el webhook `account.deleted` lo resuelva.
     */
    REFUSED,
    /** Sin credencial, red, tiempo agotado o 5xx: reintentar más tarde. */
    UNAVAILABLE
  }
}
