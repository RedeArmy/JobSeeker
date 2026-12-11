package com.usac.jobseeker.job.application.usecase.listsavedjobsearches;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.util.List;

public interface ListSavedJobSearchesUseCase {

  /** Las de la cuenta, de la más reciente a la más antigua. */
  List<SavedJobSearch> execute(AccountId account);
}
