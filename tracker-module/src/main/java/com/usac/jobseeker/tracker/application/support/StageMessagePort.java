package com.usac.jobseeker.tracker.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/** El mensaje que el reclutador dejó para la columna en que está mi postulación (REQ-R-06). */
public interface StageMessagePort {

  /** Vacío si la postulación no es mía, no está en proceso o la columna no tiene mensaje. */
  Optional<String> of(AccountId candidate, UUID applicationId);
}
