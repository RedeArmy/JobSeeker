package com.usac.jobseeker.ats.application.usecase.bulkchangeapplications;

import java.util.List;
import java.util.UUID;

public interface BulkChangeApplicationsUseCase {

  /** El resultado de **cada** postulación, en el orden pedido; nunca un éxito global. */
  List<Outcome> execute(BulkChangeApplicationsCommand command);

  /** Lo que pasó con una postulación: `OK` o el motivo por el que no se tocó. */
  record Outcome(UUID applicationId, Result result) {}

  enum Result {
    OK,
    STALE_STATE,
    INVALID_TRANSITION,
    INVALID_STATE,
    NOT_FOUND,
    INVALID
  }
}
