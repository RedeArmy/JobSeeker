package com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions;

/** Hasta cuántas cuentas vencidas devolver en una pasada del lote. */
public record ListExpiredAccountDeletionsQuery(int limit) {

  public static final int MAX_LIMIT = 1_000;

  public ListExpiredAccountDeletionsQuery {
    if (limit < 1 || limit > MAX_LIMIT) {
      throw new IllegalArgumentException("el límite debe estar entre 1 y " + MAX_LIMIT);
    }
  }
}
