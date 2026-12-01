package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** La propia cuenta pide la capacidad de reclutador (BR-ACCT-09); sale de la sesión o del token. */
public record EnableRecruiterCapabilityCommand(AccountId account) {
  public EnableRecruiterCapabilityCommand {
    Objects.requireNonNull(account, "account");
  }
}
