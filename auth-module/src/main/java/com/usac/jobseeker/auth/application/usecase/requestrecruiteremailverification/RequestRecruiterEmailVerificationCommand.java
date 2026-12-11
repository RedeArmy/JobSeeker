package com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** La cuenta pide verificar un correo de su empresa. La dirección nunca va a un log. */
public record RequestRecruiterEmailVerificationCommand(AccountId account, String address) {

  public RequestRecruiterEmailVerificationCommand {
    Objects.requireNonNull(account, "account");
  }

  @Override
  public String toString() {
    return "RequestRecruiterEmailVerificationCommand[]";
  }
}
