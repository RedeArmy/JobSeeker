package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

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
    EmploymentTerm term,
    String clientCompany,
    UUID companyId,
    UUID clientCompanyId,
    PositionDetails details) {

  public static final int NAME_MAX = 200;
  public static final int DESCRIPTION_MAX = 4000;
  private static final String START_DATE = "startDate";

  public Experience {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(company, "company");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(startDate, START_DATE);
    Objects.requireNonNull(details, "details");
  }

  /** Sin jornada ni relación declaradas. */
  public Experience(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      EmploymentTerm term,
      String clientCompany,
      UUID companyId,
      UUID clientCompanyId) {
    this(
        id,
        company,
        title,
        startDate,
        endDate,
        description,
        term,
        clientCompany,
        companyId,
        clientCompanyId,
        PositionDetails.NONE);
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

  /** Una experiencia con término y sin empresa cliente ni enlace a empresas registradas. */
  public Experience(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      EmploymentTerm term) {
    this(id, company, title, startDate, endDate, description, term, null, null, null);
  }

  public static Experience of(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description) {
    return of(id, company, title, startDate, endDate, description, null);
  }

  /**
   * Con la empresa cliente que la persona declara cuando trabaja para un tercero (ADR-0035 D19):
   * cuenta como empleador igual que la propia.
   */
  public static Experience of(
      ProfileItemId id,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      String clientCompany) {
    List<FieldViolation> violations = new ArrayList<>();
    String cleanCompany = FormatRules.singleLine("company", company, NAME_MAX, true, violations);
    String cleanTitle = FormatRules.singleLine("title", title, NAME_MAX, true, violations);
    LocalDate start = TextRules.date(START_DATE, startDate, true, violations);
    LocalDate end = TextRules.date("endDate", endDate, false, violations);
    TextRules.order("endDate", start, end, violations);
    String cleanDescription =
        FormatRules.multiLine("description", description, DESCRIPTION_MAX, false, violations);
    String cleanClient =
        FormatRules.singleLine("clientCompany", clientCompany, NAME_MAX, false, violations);
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new Experience(
        id, cleanCompany, cleanTitle, start, end, cleanDescription, null, cleanClient, null, null);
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
    return new Experience(
        id,
        company,
        title,
        startDate,
        endDate,
        description,
        type,
        clientCompany,
        companyId,
        clientCompanyId,
        details);
  }

  /** La misma experiencia con la jornada y la relación que declaró la persona (ADR-0035 D50). */
  public Experience described(PositionDetails declared) {
    return new Experience(
        id,
        company,
        title,
        startDate,
        endDate,
        description,
        term,
        clientCompany,
        companyId,
        clientCompanyId,
        declared);
  }

  /**
   * La experiencia enlazada a las empresas registradas que coinciden por nombre (ADR-0035 D4). El
   * enlace es un dato derivado: lo recalcula el sistema al escribir y cuando un operador cambia los
   * alias, nunca lo elige la persona.
   */
  public Experience linkedTo(UUID employer, UUID client) {
    return new Experience(
        id,
        company,
        title,
        startDate,
        endDate,
        description,
        term,
        clientCompany,
        employer,
        client,
        details);
  }

  public boolean isCurrent() {
    return endDate == null;
  }
}
