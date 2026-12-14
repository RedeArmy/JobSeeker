package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;
import java.util.UUID;

/**
 * De quién no debe ver vacantes un candidato: empresas y cuentas de reclutador. No dice por cuál
 * regla, porque nadie fuera de `cv` necesita saberlo (ADR-0035 §2).
 */
public record HiddenRecruiting(Set<UUID> companies, Set<AccountId> recruiters) {

  public static final HiddenRecruiting NONE = new HiddenRecruiting(Set.of(), Set.of());

  public HiddenRecruiting {
    companies = Set.copyOf(companies);
    recruiters = Set.copyOf(recruiters);
  }
}
