package com.usac.jobseeker.auth.application.usecase.reviewcompanymembership;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Un operador aprueba, rechaza o retira a un miembro (BR-ACCT-12 y 14). */
public record ReviewCompanyMembershipCommand(
    AccountId operator, AccountId target, Decision decision) {

  public ReviewCompanyMembershipCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(decision, "decision");
  }

  public enum Decision {
    APPROVE,
    REJECT,
    REMOVE
  }
}
