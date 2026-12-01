package com.usac.jobseeker.auth.application.usecase.setnotificationpreference;

import com.usac.jobseeker.common.domain.error.ValidationFailedException;

/** Cambia una preferencia de correo (ADR-0022, decisión 7). Repetirla no cambia nada. */
public interface SetNotificationPreferenceUseCase {

  /**
   * @throws ValidationFailedException si la categoría no existe
   */
  void execute(SetNotificationPreferenceCommand command);
}
