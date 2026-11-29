package com.usac.jobseeker.job.application.usecase.listjobpostings;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Una página de vacantes. Hay dos listados con reglas distintas (TDD de job §4.1): `MINE`, las
 * propias del reclutador, y `OPEN`, el listado general del candidato (BR-JOB-11). La búsqueda por
 * texto y por vector es de ADR-0023 y no está aquí.
 */
public record ListJobPostingsQuery(AccountId viewer, Scope scope, int page, int size) {

  /** Tope de una página: el listado no es una exportación. */
  public static final int MAX_SIZE = 50;

  private static final String OUT_OF_RANGE = "OUT_OF_RANGE";

  /** Qué listado se pide. */
  public enum Scope {
    /** Las vacantes propias en cualquier estado salvo eliminada; exige ser reclutador. */
    MINE,
    /** Las publicadas y las cerradas de otros, para un candidato (BR-JOB-11). */
    OPEN
  }

  public ListJobPostingsQuery {
    Objects.requireNonNull(viewer, "viewer");
    Objects.requireNonNull(scope, "scope");
    List<FieldViolation> violations = new ArrayList<>();
    if (page < 0) {
      violations.add(new FieldViolation("page", OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_SIZE) {
      violations.add(new FieldViolation("size", OUT_OF_RANGE));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
  }

  /** Cuántas filas saltar; en `long` para que una página enorme no desborde. */
  public long offset() {
    return (long) page * size;
  }
}
