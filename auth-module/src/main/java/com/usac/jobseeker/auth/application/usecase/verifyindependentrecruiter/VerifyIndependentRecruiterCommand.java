package com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Un operador concede la insignia de independiente tras revisar identidad y actividad (D23). */
public record VerifyIndependentRecruiterCommand(AccountId operator, AccountId target) {

  public VerifyIndependentRecruiterCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(target, "target");
  }
}
