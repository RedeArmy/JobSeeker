package com.usac.jobseeker.auth.application.usecase.sendnoticeemail;

/** Qué se hizo con el aviso. Todos son finales: un fallo del proveedor lanza en vez de devolver. */
public enum SendNoticeEmailResult {
  SENT,
  /** Ya estaba enviado u omitido: la bandeja entrega al menos una vez y no se repite. */
  ALREADY_DONE,
  /** El aviso ya no existe. */
  NOTICE_GONE,
  /** No se envió y no se enviará; el motivo queda en el registro de entregas. */
  SKIPPED
}
