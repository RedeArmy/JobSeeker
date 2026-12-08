package com.usac.jobseeker.job.application.usecase.validatejobeligibility;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Si una cuenta cumple las reglas de una vacante. La vacante llega como `UUID` y no como un tipo de
 * `job`: quien pregunta es otro módulo (`ats`), que no puede construir tipos de este (ARCH-04).
 */
public record ValidateJobEligibilityQuery(AccountId candidate, UUID jobPostingId) {

  public ValidateJobEligibilityQuery {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }
}
