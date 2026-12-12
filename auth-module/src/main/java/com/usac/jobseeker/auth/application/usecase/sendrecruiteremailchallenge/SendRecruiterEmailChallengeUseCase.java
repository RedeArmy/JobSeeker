package com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge;

import java.util.UUID;

/** Envía el correo de un desafío de verificación pedido (ADR-0029 enmienda 1). */
public interface SendRecruiterEmailChallengeUseCase {

  /**
   * @throws com.usac.jobseeker.common.application.mail.EmailDeliveryException si el proveedor no lo
   *     acepta: la bandeja reintenta con retroceso
   */
  Result execute(UUID challengeId);

  enum Result {
    SENT,
    /** Ya no está pendiente, ya se envió o venció: no hay nada que hacer. */
    SKIPPED,
    /** Sin proveedor o sin URL pública no se puede enviar y reintentar no lo arregla. */
    NOT_CONFIGURED
  }
}
