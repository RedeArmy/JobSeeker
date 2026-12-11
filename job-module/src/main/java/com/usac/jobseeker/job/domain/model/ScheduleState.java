package com.usac.jobseeker.job.domain.model;

/** El ciclo de vida de la programación misma, distinto del de la vacante (BR-JOB-16, 17, 18). */
public enum ScheduleState {
  PENDING,
  EXECUTED,
  CANCELLED,
  SKIPPED
}
