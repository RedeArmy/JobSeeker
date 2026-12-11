package com.usac.jobseeker.job.domain.model;

import java.time.Duration;

/** Cada cuánto se revisa una búsqueda guardada y se avisa si hay vacantes nuevas (REQ-C-02). */
public enum SearchAlertFrequency {
  DAILY(Duration.ofDays(1)),
  WEEKLY(Duration.ofDays(7));

  private final Duration period;

  SearchAlertFrequency(Duration interval) {
    this.period = interval;
  }

  /** El tiempo mínimo entre dos revisiones: el tope de frecuencia de las alertas. */
  public Duration interval() {
    return period;
  }
}
