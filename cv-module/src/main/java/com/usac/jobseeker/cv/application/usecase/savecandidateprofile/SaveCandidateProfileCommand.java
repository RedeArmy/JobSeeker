package com.usac.jobseeker.cv.application.usecase.savecandidateprofile;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.AvailabilityStatus;
import com.usac.jobseeker.cv.domain.model.SalaryPeriod;
import com.usac.jobseeker.cv.domain.model.WorkModality;
import com.usac.jobseeker.cv.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Guardar el perfil de candidato de la propia cuenta: el identificador sale del token, nunca del
 * cuerpo. La versión esperada es la que el cliente leyó; 0 significa «creo el perfil por primera
 * vez». La descubribilidad y la disponibilidad solo viajan al crearlo (`visibility`), para que la
 * persona elija antes de ser visible (ADR-0035 §7); después tienen sus propios casos de uso.
 */
public record SaveCandidateProfileCommand(
    AccountId accountId,
    String contactEmail,
    String contactPhone,
    String countryOfResidence,
    WorkModality desiredModality,
    WorkSchedule preferredWorkSchedule,
    Boolean relocationWillingness,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    SalaryPeriod salaryPeriod,
    long expectedVersion,
    InitialVisibility visibility) {

  /** Lo que la persona elige al crear; un campo nulo deja el valor por omisión. */
  public record InitialVisibility(Boolean discoverable, AvailabilityStatus availability) {

    public static final InitialVisibility DEFAULT = new InitialVisibility(null, null);
  }

  /** Sin elección de visibilidad: la de siempre al crear, ninguna al editar. */
  public SaveCandidateProfileCommand(
      AccountId accountId,
      String contactEmail,
      String contactPhone,
      String countryOfResidence,
      WorkModality desiredModality,
      WorkSchedule preferredWorkSchedule,
      Boolean relocationWillingness,
      BigDecimal salaryMin,
      BigDecimal salaryMax,
      String salaryCurrency,
      SalaryPeriod salaryPeriod,
      long expectedVersion) {
    this(
        accountId,
        contactEmail,
        contactPhone,
        countryOfResidence,
        desiredModality,
        preferredWorkSchedule,
        relocationWillingness,
        salaryMin,
        salaryMax,
        salaryCurrency,
        salaryPeriod,
        expectedVersion,
        InitialVisibility.DEFAULT);
  }

  public SaveCandidateProfileCommand {
    Objects.requireNonNull(visibility, "visibility");
    Objects.requireNonNull(accountId, "accountId");
    if (expectedVersion < 0) {
      throw new ValidationFailedException(List.of(new FieldViolation("version", "INVALID")));
    }
  }
}
