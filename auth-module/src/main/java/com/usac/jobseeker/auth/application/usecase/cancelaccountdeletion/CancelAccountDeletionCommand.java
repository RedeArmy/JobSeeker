package com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Un login interactivo de una cuenta que quizá tenía la eliminación pendiente. */
public record CancelAccountDeletionCommand(AccountId account) {

  public CancelAccountDeletionCommand {
    Objects.requireNonNull(account, "account");
  }
}
