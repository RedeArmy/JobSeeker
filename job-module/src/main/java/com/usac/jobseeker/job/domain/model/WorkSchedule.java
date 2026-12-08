package com.usac.jobseeker.job.domain.model;

/**
 * La jornada que exige una regla de elegibilidad. Es la misma escala que usa `cv` para la jornada
 * preferida del candidato, pero propia de `job` (ARCH-04): el contrato entre ambos es el nombre.
 */
public enum WorkSchedule {
  FULL_TIME,
  PART_TIME,
  WEEKENDS
}
