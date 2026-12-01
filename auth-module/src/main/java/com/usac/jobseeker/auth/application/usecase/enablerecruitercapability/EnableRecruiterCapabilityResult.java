package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.util.Objects;

/**
 * @param changed falso si la cuenta ya tenía la capacidad: pedirla dos veces no cambia nada
 * @param verification la confianza actual (BR-ACCT-10); `UNVERIFIED` al pedirla por primera vez
 */
public record EnableRecruiterCapabilityResult(boolean changed, RecruiterVerification verification) {
  public EnableRecruiterCapabilityResult {
    Objects.requireNonNull(verification, "verification");
  }
}
