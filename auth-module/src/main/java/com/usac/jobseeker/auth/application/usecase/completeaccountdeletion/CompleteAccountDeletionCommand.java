package com.usac.jobseeker.auth.application.usecase.completeaccountdeletion;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** El lote cierra la eliminación de una cuenta cuyo plazo venció. */
public record CompleteAccountDeletionCommand(AccountId account) {

  public CompleteAccountDeletionCommand {
    Objects.requireNonNull(account, "account");
  }
}
