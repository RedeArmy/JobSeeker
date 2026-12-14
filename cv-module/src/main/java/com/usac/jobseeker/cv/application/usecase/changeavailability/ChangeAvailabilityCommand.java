package com.usac.jobseeker.cv.application.usecase.changeavailability;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.domain.model.AvailabilityStatus;
import java.util.List;
import java.util.Objects;

/**
 * Declarar el estado de disponibilidad (BR-CAND-04). Volver a `OPEN` es válido: es retirar la
 * declaración. Un estado ausente no lo es: sería un olvido, no una decisión, y `UNSET` no es un
 * estado que una persona declare (lo ve quien fue excluido, BR-VIS-06).
 */
public record ChangeAvailabilityCommand(
    AccountId accountId, AvailabilityStatus status, long expectedVersion) {

  public ChangeAvailabilityCommand {
    Objects.requireNonNull(accountId, "accountId");
    if (status == null) {
      throw new ValidationFailedException(List.of(new FieldViolation("status", "REQUIRED")));
    }
    if (status == AvailabilityStatus.UNSET) {
      throw new ValidationFailedException(List.of(new FieldViolation("status", "INVALID")));
    }
    CandidateChange.requireValidVersion(expectedVersion);
  }
}
