package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import java.time.Duration;
import java.util.Objects;

/**
 * Los topes de contactos nuevos por ventana (BR-MSG-06, D27). Un independiente tiene una cuota
 * menor y por omisión no escribe a «No disponible» (BR-MSG-04, D23).
 */
public record ContactQuotaPolicy(Limit company, Limit independent, Duration window) {

  /** Cuántos contactos en total y cuántos de ellos a candidatos «No disponible». */
  public record Limit(int total, int unavailable) {

    public Limit {
      if (total < 0 || unavailable < 0 || unavailable > total) {
        throw new IllegalArgumentException("límite de contactos inválido");
      }
    }
  }

  public ContactQuotaPolicy {
    Objects.requireNonNull(company, "company");
    Objects.requireNonNull(independent, "independent");
    Objects.requireNonNull(window, "window");
    if (window.isNegative() || window.isZero()) {
      throw new IllegalArgumentException("la ventana de la cuota debe ser positiva");
    }
  }
}
