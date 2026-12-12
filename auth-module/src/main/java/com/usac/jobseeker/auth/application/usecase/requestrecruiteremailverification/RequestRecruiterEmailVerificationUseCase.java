package com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification;

import java.time.Instant;
import java.util.UUID;

/** Pide el correo de verificación a una dirección del dominio de la empresa (ADR-0029 enm. 1). */
public interface RequestRecruiterEmailVerificationUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la bandera está apagada
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException si no es
   *     reclutadora o está suspendida
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException `ALREADY_VERIFIED`,
   *     `NO_COMPANY`, `NO_DOMAINS`, `INVALID` o `WRONG_DOMAIN` (en `email`), o `TOO_MANY`
   * @throws com.usac.jobseeker.common.domain.error.UpstreamUnavailableException si no hay proveedor
   *     de correo
   */
  Result execute(RequestRecruiterEmailVerificationCommand command);

  /** El desafío creado y hasta cuándo vale; nunca la dirección. */
  record Result(UUID challengeId, Instant expiresAt) {}
}
