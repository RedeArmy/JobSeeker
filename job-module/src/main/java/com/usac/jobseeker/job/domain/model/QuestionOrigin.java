package com.usac.jobseeker.job.domain.model;

/**
 * De qué bolsa se copió una pregunta de la vacante (BR-APPQ-11). Solo se recuerda: la copia es de
 * la vacante y un cambio en la bolsa nunca la altera. `SAVED` llega con las preguntas guardadas
 * (TDD de job §10.9, sub-paso 3).
 */
public enum QuestionOrigin {
  STANDARD,
  SAVED
}
