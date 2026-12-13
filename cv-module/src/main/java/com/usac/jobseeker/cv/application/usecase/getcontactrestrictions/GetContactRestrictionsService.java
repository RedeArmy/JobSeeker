package com.usac.jobseeker.cv.application.usecase.getcontactrestrictions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetContactRestrictionsService implements GetContactRestrictionsUseCase {

  private final ContactRestrictionsPort restrictions;
  private final RecruiterCompanyPort companies;
  private final FeatureFlagsPort flags;
  private final Clock clock;

  public GetContactRestrictionsService(
      ContactRestrictionsPort restrictions,
      RecruiterCompanyPort companies,
      FeatureFlagsPort flags,
      Clock clock) {
    this.restrictions = Objects.requireNonNull(restrictions, "restrictions");
    this.companies = Objects.requireNonNull(companies, "companies");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public Set<AccountId> execute(AccountId recruiter) {
    boolean discovery = flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter);
    var company = companies.companyOf(recruiter);
    Set<AccountId> restricted = new HashSet<>(restrictions.excludedByRecruiter(recruiter));
    company.ifPresent(c -> restricted.addAll(restrictions.whoExcludedCompany(c.nameKeys())));
    if (discovery) {
      restricted.addAll(restrictions.whoExcludedAccount(recruiter));
      company.ifPresent(
          c -> restricted.addAll(restrictions.employedAt(c.id(), LocalDate.now(clock))));
    }
    restricted.remove(recruiter);
    return restricted;
  }
}
