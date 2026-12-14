package com.usac.jobseeker.cv.application.usecase.manageexperiences;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ProfileChange;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Añadir un elemento a experiencias laborales. La cuenta sale del token, nunca del cuerpo. La
 * versión es la del perfil que el cliente leyó: si otra edición se guardó antes, se rechaza en vez
 * de pisarla.
 */
public record AddExperienceCommand(
    AccountId accountId,
    long expectedVersion,
    String company,
    String title,
    LocalDate startDate,
    LocalDate endDate,
    String description,
    EmploymentTerm term,
    String clientCompany,
    PositionDetails details) {

  public AddExperienceCommand {
    Objects.requireNonNull(accountId, "accountId");
    ProfileChange.requireValidVersion(expectedVersion);
  }

  public AddExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description) {
    this(accountId, expectedVersion, company, title, startDate, endDate, description, null, null);
  }

  public AddExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      EmploymentTerm term) {
    this(accountId, expectedVersion, company, title, startDate, endDate, description, term, null);
  }

  /** Sin jornada ni relación declaradas. */
  public AddExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      EmploymentTerm term,
      String clientCompany) {
    this(
        accountId,
        expectedVersion,
        company,
        title,
        startDate,
        endDate,
        description,
        term,
        clientCompany,
        PositionDetails.NONE);
  }
}
