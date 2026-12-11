package com.usac.jobseeker.job.application.usecase.listsavedjobsearches;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.util.List;
import java.util.Objects;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Misma puerta que el alta.
 */
public class ListSavedJobSearchesService implements ListSavedJobSearchesUseCase {

  private final CapabilityPort capabilities;
  private final SavedJobSearchStorePort searches;
  private final FeatureFlagsPort flags;

  public ListSavedJobSearchesService(
      CapabilityPort capabilities, SavedJobSearchStorePort searches, FeatureFlagsPort flags) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.searches = Objects.requireNonNull(searches, "searches");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  public List<SavedJobSearch> execute(AccountId account) {
    if (!capabilities.isCandidate(account)) {
      throw new ForbiddenCapabilityException();
    }
    if (!flags.isEnabledFor(FeatureFlags.SAVED_SEARCH_ALERTS, account)) {
      throw new NotFoundException();
    }
    return searches.findByAccount(account);
  }
}
