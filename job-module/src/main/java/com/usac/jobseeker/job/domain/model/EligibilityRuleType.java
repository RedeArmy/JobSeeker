package com.usac.jobseeker.job.domain.model;

/**
 * El catálogo cerrado de reglas de elegibilidad (BR-ELIG-01). No incluye edad, género ni ninguna
 * categoría protegida: añadir un tipo exige evaluarlo antes, nunca una configuración libre del
 * reclutador. El operador de cada tipo está implícito en él (ADR-0007).
 */
public enum EligibilityRuleType {
  COUNTRY_OF_RESIDENCE,
  WORK_AUTHORIZATION,
  ACADEMIC_LEVEL,
  YEARS_OF_EXPERIENCE,
  MODALITY,
  AVAILABILITY_SCHEDULE,
  LANGUAGE_PROFICIENCY,
  RELOCATION_WILLINGNESS,
  SALARY_EXPECTATION
}
