package com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications;

import java.util.Optional;

/**
 * La baja de un clic desde el enlace del correo (ADR-0022, decisión 6). La ficha firmada es la
 * única autorización: quien la abre no tiene sesión. Toda ficha inválida responde igual (vacío).
 */
public interface UnsubscribeFromNotificationsUseCase {

  /** A qué categoría daría de baja la ficha, sin cambiar nada: la usa la página de confirmación. */
  Optional<String> inspect(String token);

  /** Apaga la categoría de la ficha y la devuelve; repetirla no cambia nada. */
  Optional<String> execute(String token);
}
