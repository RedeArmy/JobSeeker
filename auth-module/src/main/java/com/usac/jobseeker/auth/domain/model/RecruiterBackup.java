package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Quién respalda a quién y en qué empresa (BR-ACCT-13); vale cuando el respaldo acepta. */
public record RecruiterBackup(AccountId owner, AccountId backup, UUID companyId, boolean accepted) {

  public RecruiterBackup {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(backup, "backup");
    Objects.requireNonNull(companyId, "companyId");
  }
}
