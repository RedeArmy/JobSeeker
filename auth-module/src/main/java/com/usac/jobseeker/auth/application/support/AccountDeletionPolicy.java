package com.usac.jobseeker.auth.application.support;

import java.time.Duration;

/**
 * El plazo de gracia de una eliminación (BR-DATA-04, `jobseeker.auth.account-deletion`): se
 * configura, no se fija en el código, y se limita para que un error de configuración no anonimice
 * en el acto ni deje la solicitud sin plazo real.
 */
public record AccountDeletionPolicy(int gracePeriodDays) {

  public static final int MIN_DAYS = 1;
  public static final int MAX_DAYS = 365;

  public AccountDeletionPolicy {
    if (gracePeriodDays < MIN_DAYS || gracePeriodDays > MAX_DAYS) {
      throw new IllegalArgumentException(
          "el plazo de gracia debe estar entre " + MIN_DAYS + " y " + MAX_DAYS + " días");
    }
  }

  public Duration gracePeriod() {
    return Duration.ofDays(gracePeriodDays);
  }
}
