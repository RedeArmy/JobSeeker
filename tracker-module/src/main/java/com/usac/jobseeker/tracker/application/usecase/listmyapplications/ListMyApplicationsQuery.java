package com.usac.jobseeker.tracker.application.usecase.listmyapplications;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Una página de las postulaciones de quien llama; la cuenta sale del token.
 *
 * <p>TD-080: la lista se pagina porque la actividad de una persona no tiene límite. `page` va
 * acotada para que `page * size` no desborde un entero.
 *
 * @param page desde 0
 * @param size de 1 a {@link #MAX_SIZE}
 */
public record ListMyApplicationsQuery(AccountId candidate, int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = 10_000;

  private static final String OUT_OF_RANGE = "OUT_OF_RANGE";

  public ListMyApplicationsQuery {
    Objects.requireNonNull(candidate, "candidate");
    List<FieldViolation> violations = new ArrayList<>();
    if (page < 0 || page > MAX_PAGE) {
      violations.add(new FieldViolation("page", OUT_OF_RANGE));
    }
    if (size <= 0 || size > MAX_SIZE) {
      violations.add(new FieldViolation("size", OUT_OF_RANGE));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
  }

  /** La primera página con el tamaño por omisión. */
  public static ListMyApplicationsQuery first(AccountId candidate) {
    return new ListMyApplicationsQuery(candidate, 0, DEFAULT_SIZE);
  }
}
