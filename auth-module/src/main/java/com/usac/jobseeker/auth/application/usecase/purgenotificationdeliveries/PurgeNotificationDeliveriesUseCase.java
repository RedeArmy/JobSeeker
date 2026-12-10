package com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries;

/**
 * Puerto de entrada: borrar los registros de entrega de correo más viejos que su retención
 * (TD-080).
 */
public interface PurgeNotificationDeliveriesUseCase {

  /** Cuántos registros se borraron en la pasada. */
  int execute();
}
