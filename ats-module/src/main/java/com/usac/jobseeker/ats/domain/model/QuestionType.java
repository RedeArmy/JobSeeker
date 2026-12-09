package com.usac.jobseeker.ats.domain.model;

/**
 * Los tipos de pregunta que `ats` guarda y valida: los de una solicitud de información adicional
 * (BR-FUP-01) y los del formulario de postulación (BR-APPQ-01), salvo la carga de archivo, que
 * espera al almacén de adjuntos (sub-paso 6 del TDD de job §10.9).
 */
public enum QuestionType {
  TEXT,
  YES_NO,
  NUMBER,
  SINGLE_CHOICE,
  MULTIPLE_CHOICE,
  /**
   * Un archivo que subió el candidato; el valor de la respuesta es el identificador del archivo.
   */
  FILE_UPLOAD;

  public boolean hasOptions() {
    return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE;
  }
}
