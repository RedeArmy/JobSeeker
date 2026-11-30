package com.usac.jobseeker.auth.application.usecase.requestaccountdeletion;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** El titular pide eliminar su cuenta (BR-DATA-02); la cuenta sale del token, nunca del cuerpo. */
public record RequestAccountDeletionCommand(AccountId account) {

  public RequestAccountDeletionCommand {
    Objects.requireNonNull(account, "account");
  }
}
