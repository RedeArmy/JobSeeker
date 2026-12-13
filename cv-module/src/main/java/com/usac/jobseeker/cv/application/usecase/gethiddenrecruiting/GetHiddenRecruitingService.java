package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.GetCurrentEmployersUseCase;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetHiddenRecruitingService implements GetHiddenRecruitingUseCase {

  private final HiddenListsPort lists;
  private final CompanyRegistryPort registry;
  private final GetCurrentEmployersUseCase employers;
  private final FeatureFlagsPort flags;

  public GetHiddenRecruitingService(
      HiddenListsPort lists,
      CompanyRegistryPort registry,
      GetCurrentEmployersUseCase employers,
      FeatureFlagsPort flags) {
    this.lists = Objects.requireNonNull(lists, "lists");
    this.registry = Objects.requireNonNull(registry, "registry");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public HiddenRecruiting execute(AccountId candidate) {
    if (!flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, candidate)) {
      return HiddenRecruiting.NONE;
    }
    Set<UUID> companies =
        new HashSet<>(employers.execute(List.of(candidate)).getOrDefault(candidate, Set.of()));
    List<String> names = lists.excludedCompanyNames(candidate);
    if (!names.isEmpty()) {
      companies.addAll(registry.companiesNamed(names));
    }
    Set<AccountId> recruiters = new HashSet<>(lists.excludedAccounts(candidate));
    recruiters.addAll(lists.recruitersWhoExcluded(candidate));
    if (!companies.isEmpty()) {
      recruiters.addAll(registry.membersOf(companies));
    }
    // Nunca se oculta lo propio: quien trabaja en una empresa sigue gestionando sus vacantes.
    recruiters.remove(candidate);
    return new HiddenRecruiting(companies, recruiters);
  }
}
