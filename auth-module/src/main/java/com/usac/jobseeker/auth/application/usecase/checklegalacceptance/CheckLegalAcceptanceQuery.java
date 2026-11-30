package com.usac.jobseeker.auth.application.usecase.checklegalacceptance;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** ¿Le falta a esta cuenta aceptar algo? */
public record CheckLegalAcceptanceQuery(AccountId account) {

  public CheckLegalAcceptanceQuery {
    Objects.requireNonNull(account, "account");
  }
}
