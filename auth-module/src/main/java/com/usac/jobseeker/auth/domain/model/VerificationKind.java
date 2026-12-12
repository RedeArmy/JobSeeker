package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.model.RecruiterBadge;

/** A qué clase de reclutador corresponde la verificación; de ella sale la insignia (D43). */
public enum VerificationKind {
  COMPANY(RecruiterBadge.COMPANY),
  INDEPENDENT(RecruiterBadge.INDEPENDENT);

  private final RecruiterBadge shown;

  VerificationKind(RecruiterBadge badge) {
    this.shown = badge;
  }

  public RecruiterBadge badge() {
    return shown;
  }
}
