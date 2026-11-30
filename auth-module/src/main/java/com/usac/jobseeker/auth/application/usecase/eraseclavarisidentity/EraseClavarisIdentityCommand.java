package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Borrar en Clavaris la identidad de una cuenta ya anonimizada (BR-DATA-06). */
public record EraseClavarisIdentityCommand(AccountId account) {

  public EraseClavarisIdentityCommand {
    Objects.requireNonNull(account, "account");
  }
}
