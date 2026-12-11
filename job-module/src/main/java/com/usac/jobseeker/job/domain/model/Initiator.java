package com.usac.jobseeker.job.domain.model;

/**
 * Quién provoca una transición: el dueño a mano, el sistema (el archivado automático, BR-JOB-14) o
 * una programación del dueño que llegó a su fecha (BR-JOB-12). `SCHEDULED` es distinto de `SYSTEM`
 * a propósito: así «archivar es solo del sistema» no se debilita al admitir las programadas.
 */
public enum Initiator {
  OWNER,
  SYSTEM,
  SCHEDULED
}
