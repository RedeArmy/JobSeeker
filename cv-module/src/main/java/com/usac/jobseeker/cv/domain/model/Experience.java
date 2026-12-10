package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Una experiencia laboral. Sin fecha de fin es la actual. Se construye por {@link #of}, que valida
 * todo y reúne las violaciones; el nombre de la empresa no entra en la representación canónica que
 * se embebe, pero sí se muestra al titular (`02-hld-system-design.md` §4.3).
 */
public record Experience(
    ProfileItemId id,
    String company,
    String title,
    LocalDate startDate,
    LocalDate endDate,
    String description,
    EmploymentTerm term) {

  public static final int NAME_MAX = 200;
  public static final int DESCRIPTION_MAX = 4000;
  private static final String START_DATE = "startDate";

  public Experience {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(company, "company");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(startDate, START_DATE);
  }

  /** Una experiencia sin término declarado. */
  public Experience(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description) {
    this(id, company, title, startDate, endDate, description, null);
  }

  public static Experience of(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description) {
    List<FieldViolation> violations = new ArrayList<>();
    String cleanCompany = FormatRules.singleLine("company", company, NAME_MAX, true, violations);
    String cleanTitle = FormatRules.singleLine("title", title, NAME_MAX, true, violations);
    LocalDate start = TextRules.date(START_DATE, startDate, true, violations);
    LocalDate end = TextRules.date("endDate", endDate, false, violations);
    TextRules.order("endDate", start, end, violations);
    String cleanDescription =
        FormatRules.multiLine("description", description, DESCRIPTION_MAX, false, violations);
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new Experience(id, cleanCompany, cleanTitle, start, end, cleanDescription);
  }

  /**
   * La experiencia tal como se guarda hoy. El inicio no puede ser futuro: es algo que ya empezó. El
   * fin sí puede serlo y entonces el puesto tiene término; si la persona no dijo de qué tipo, es
   * {@code TEMPORARY}. Los años se cuentan solo hasta hoy. Se aplica al escribir y no en {@link
   * #of}, que reconstruye lo guardado.
   */
  public Experience declaredOn(LocalDate today, EmploymentTerm chosen) {
    if (startDate.isAfter(today)) {
      throw new ValidationFailedException(List.of(new FieldViolation(START_DATE, "FUTURE_DATE")));
    }
    EmploymentTerm type = chosen;
    if (type == null && endDate != null && endDate.isAfter(today)) {
      type = EmploymentTerm.TEMPORARY;
    }
    return new Experience(id, company, title, startDate, endDate, description, type);
  }

  public boolean isCurrent() {
    return endDate == null;
  }
}
