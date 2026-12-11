package com.usac.jobseeker.job.application.usecase.managesavedjobsearches;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.util.Objects;
import java.util.UUID;

/** Guardar o quitar una búsqueda propia. La cuenta sale del token. */
public sealed interface ManageSavedJobSearchesCommand {

  AccountId account();

  record Add(
      AccountId account,
      String text,
      WorkModality modality,
      String country,
      SearchAlertFrequency frequency)
      implements ManageSavedJobSearchesCommand {
    public Add {
      Objects.requireNonNull(account, "account");
    }
  }

  record Remove(AccountId account, UUID searchId) implements ManageSavedJobSearchesCommand {
    public Remove {
      Objects.requireNonNull(account, "account");
      Objects.requireNonNull(searchId, "searchId");
    }
  }
}
