package com.usac.jobseeker.auth.application.support;

import java.time.Duration;
import java.util.Objects;

/**
 * Los plazos de la medición (tdd/product-measurement.md §2); configurables, nunca en el código.
 *
 * @param surveyAfter antigüedad de la cuenta para ofrecer la encuesta
 * @param surveyEvery plazo entre una respuesta (o un descarte) y la siguiente invitación
 * @param activeFromDay primer día, desde el registro, de la ventana de adopción
 * @param activeToDay último día de la ventana
 */
public record MeasurementPolicy(
    Duration surveyAfter, Duration surveyEvery, int activeFromDay, int activeToDay) {
  public MeasurementPolicy {
    Objects.requireNonNull(surveyAfter, "surveyAfter");
    Objects.requireNonNull(surveyEvery, "surveyEvery");
    if (surveyEvery.isZero() || surveyEvery.isNegative() || surveyAfter.isNegative()) {
      throw new IllegalArgumentException("los plazos de la encuesta no son válidos");
    }
    if (activeFromDay < 1 || activeToDay < activeFromDay) {
      throw new IllegalArgumentException("la ventana de adopción no es válida");
    }
  }
}
