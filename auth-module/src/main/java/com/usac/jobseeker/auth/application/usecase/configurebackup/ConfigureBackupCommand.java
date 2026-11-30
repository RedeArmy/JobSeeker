package com.usac.jobseeker.auth.application.usecase.configurebackup;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** El titular elige a un colega como respaldo (BR-ACCT-13). */
public record ConfigureBackupCommand(AccountId owner, AccountId backup) {

  public ConfigureBackupCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(backup, "backup");
  }
}
