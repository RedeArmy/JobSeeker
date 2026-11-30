package com.usac.jobseeker.auth.application.usecase.acceptbackup;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** El designado acepta ser el respaldo de `owner` (BR-ACCT-13). */
public record AcceptBackupCommand(AccountId backup, AccountId owner) {

  public AcceptBackupCommand {
    Objects.requireNonNull(backup, "backup");
    Objects.requireNonNull(owner, "owner");
  }
}
