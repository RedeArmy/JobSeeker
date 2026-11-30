package com.usac.jobseeker.job.application.usecase.reassignownerpostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Lo que pasó con la cuenta dueña (tdd/company-backup.md §4). */
public sealed interface ReassignOwnerPostingsCommand {

  AccountId owner();

  /** Pidió eliminarse o canceló: el estado actual dice cuál de las dos. */
  record DeletionStateChanged(AccountId owner) implements ReassignOwnerPostingsCommand {
    public DeletionStateChanged {
      Objects.requireNonNull(owner, "owner");
    }
  }

  /** Venció la gracia. */
  record Anonymized(AccountId owner) implements ReassignOwnerPostingsCommand {
    public Anonymized {
      Objects.requireNonNull(owner, "owner");
    }
  }

  /** Dejó la empresa; `backup` era su respaldo aceptado en ese momento. */
  record LeftCompany(AccountId owner, UUID companyId, Optional<AccountId> backup)
      implements ReassignOwnerPostingsCommand {
    public LeftCompany {
      Objects.requireNonNull(owner, "owner");
      Objects.requireNonNull(companyId, "companyId");
      Objects.requireNonNull(backup, "backup");
    }
  }
}
