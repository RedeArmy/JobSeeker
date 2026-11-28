package com.usac.jobseeker.ats.application.usecase.decideapplication;

import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Contratar o descartar. El reclutador sale del token.
 *
 * @param reason obligatorio al descartar (D5, REQ-R-03) y prohibido al contratar: un motivo de
 *     descarte en una contratación sería un dato incoherente
 * @param expectedVersion la versión que el reclutador leyó (compare-and-set, §3.1)
 */
public record DecideApplicationCommand(
    AccountId recruiter,
    UUID applicationId,
    Decision decision,
    RejectionReason reason,
    long expectedVersion) {

  /** El final que decide el reclutador. */
  public enum Decision {
    HIRED,
    REJECTED
  }

  public DecideApplicationCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(decision, "decision");
    if (decision == Decision.HIRED && reason != null) {
      throw new ValidationFailedException(List.of(new FieldViolation("reason", "NOT_ALLOWED")));
    }
  }
}
