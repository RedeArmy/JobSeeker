package com.usac.jobseeker.cv.application.usecase.manageexperiences;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ProfileChange;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Reemplazar un elemento de experiencias laborales. Solo se encuentra si es del perfil de quien
 * llama.
 */
public record UpdateExperienceCommand(
    AccountId accountId,
    long expectedVersion,
    UUID itemId,
    String company,
    String title,
    LocalDate startDate,
    LocalDate endDate,
    String description,
    EmploymentTerm term,
    String clientCompany,
    PositionDetails details) {

  public UpdateExperienceCommand {
    Objects.requireNonNull(accountId, "accountId");
    Objects.requireNonNull(itemId, "itemId");
    ProfileChange.requireValidVersion(expectedVersion);
  }

  public UpdateExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      UUID itemId,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description) {
    this(
        accountId,
        expectedVersion,
        itemId,
        company,
        title,
        startDate,
        endDate,
        description,
        null,
        null);
  }

  public UpdateExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      UUID itemId,
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      EmploymentTerm term) {
    this(
        accountId,
        expectedVersion,
        itemId,
        company,
        title,
        startDate,
        endDate,
        description,
        term,
        null);
  }

  /** Sin jornada ni relación declaradas. */
  public UpdateExperienceCommand(
      AccountId accountId,
      long expectedVersion,
      UUID itemId,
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
        itemId,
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
