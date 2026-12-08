package com.usac.jobseeker.ats.domain.model;

/**
 * Los tipos de pregunta de una solicitud de información adicional (BR-FUP-01): los de BR-APPQ-01
 * salvo la carga de archivo, que espera al almacén de adjuntos de la Ola 2 (TDD de ats §12).
 */
public enum FollowUpQuestionType {
  TEXT,
  YES_NO,
  NUMBER,
  SINGLE_CHOICE,
  MULTIPLE_CHOICE;

  public boolean hasOptions() {
    return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE;
  }
}
