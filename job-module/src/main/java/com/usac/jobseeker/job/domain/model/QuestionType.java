package com.usac.jobseeker.job.domain.model;

/**
 * Los tipos de pregunta de postulación (BR-APPQ-01). La carga de archivo llega con el almacén de
 * adjuntos (TDD de job §10.9, sub-paso 6); hasta entonces no se puede configurar.
 */
public enum QuestionType {
  TEXT,
  YES_NO,
  NUMBER,
  SINGLE_CHOICE,
  MULTIPLE_CHOICE,
  /** Un archivo que sube el candidato (BR-APPQ-01); nunca se vincula al perfil ni se prellena. */
  FILE_UPLOAD;

  /** Solo las de opción llevan una lista de opciones escrita por el reclutador. */
  public boolean hasOptions() {
    return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE;
  }
}
