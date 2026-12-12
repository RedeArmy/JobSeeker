package com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** La cuenta con sesión abre el enlace del correo. La ficha nunca va a un log. */
public record ConfirmRecruiterEmailVerificationCommand(AccountId account, String token) {

  public ConfirmRecruiterEmailVerificationCommand {
    Objects.requireNonNull(account, "account");
  }

  @Override
  public String toString() {
    return "ConfirmRecruiterEmailVerificationCommand[]";
  }
}
