package com.usac.jobseeker.job.domain.model;

/**
 * De dónde salió el vínculo de una pregunta a un campo del perfil: lo declaró el reclutador
 * (BR-APPQ-03) o aceptó una sugerencia por similitud (BR-APPQ-04). Se guarda para auditar el uso de
 * la sugerencia, que nunca se aplica sola.
 */
public enum MappingSource {
  MANUAL,
  AI_SUGGESTED_ACCEPTED
}
