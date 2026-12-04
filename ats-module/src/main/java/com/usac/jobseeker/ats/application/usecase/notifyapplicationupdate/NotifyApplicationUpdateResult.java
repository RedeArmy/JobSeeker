package com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate;

/** Qué se hizo con el cambio. Todos son finales. */
public enum NotifyApplicationUpdateResult {
  NOTIFIED,
  /** El evento ya se había atendido: la bandeja entrega al menos una vez. */
  DUPLICATE,
  /** Lo hizo el propio candidato (retirarse): no se le avisa de su propia acción. */
  OWN_ACTION,
  /** La bandera `application-update-notices` está apagada para esta cuenta. */
  DISABLED,
  /** La postulación ya no existe. */
  GONE
}
