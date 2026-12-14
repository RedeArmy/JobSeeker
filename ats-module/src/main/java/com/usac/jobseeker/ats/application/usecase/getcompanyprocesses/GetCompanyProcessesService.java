package com.usac.jobseeker.ats.application.usecase.getcompanyprocesses;

import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCompanyProcessesService implements GetCompanyProcessesUseCase {

  private final ColleaguePostingsPort postings;
  private final CompanyPostingsPort companyPostings;
  private final CompanyProcessStorePort store;
  private final FeatureFlagsPort flags;

  public GetCompanyProcessesService(
      ColleaguePostingsPort postings,
      CompanyPostingsPort companyPostings,
      CompanyProcessStorePort store,
      FeatureFlagsPort flags) {
    this.companyPostings = Objects.requireNonNull(companyPostings, "companyPostings");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.store = Objects.requireNonNull(store, "store");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public Set<AccountId> inProcessWithColleagues(AccountId recruiter) {
    if (!enabled(recruiter)) {
      return Set.of();
    }
    var colleagues = postings.of(recruiter);
    return colleagues.isEmpty() ? Set.of() : store.activeCandidates(colleagues);
  }

  @Override
  @Transactional(readOnly = true)
  public Set<AccountId> alreadyApplied(AccountId recruiter, UUID jobPostingId) {
    return enabled(recruiter) ? store.candidatesOf(jobPostingId) : Set.of();
  }

  @Override
  @Transactional(readOnly = true)
  public Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> candidates) {
    if (!enabled(recruiter) || candidates.isEmpty()) {
      return Set.of();
    }
    var ids = companyPostings.of(recruiter).stream().map(CompanyPostingsPort.Posting::id).toList();
    return ids.isEmpty() ? Set.of() : store.candidatesAmong(ids, candidates);
  }

  private boolean enabled(AccountId recruiter) {
    return flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter);
  }
}
