package com.usac.jobseeker.auth.application.usecase.recordaccountcontact;

/**
 * Guarda la copia del correo de la cuenta al iniciar sesión (ADR-0022, decisión 2). Es idempotente
 * y respeta el orden: una fuente más vieja que la guardada no la reemplaza.
 */
public interface RecordAccountContactUseCase {

  /** `true` si la copia cambió. */
  boolean execute(RecordAccountContactCommand command);
}
