package com.usac.jobseeker.auth.application.usecase.sendnoticeemail;

import com.usac.jobseeker.common.application.mail.EmailDeliveryException;

/**
 * Decide si un aviso sale por correo y lo envía (ADR-0022, decisión 4). Es idempotente por (aviso,
 * canal).
 */
public interface SendNoticeEmailUseCase {

  /**
   * @throws EmailDeliveryException si el proveedor no aceptó el mensaje; la bandeja reintenta
   */
  SendNoticeEmailResult execute(SendNoticeEmailCommand command);
}
