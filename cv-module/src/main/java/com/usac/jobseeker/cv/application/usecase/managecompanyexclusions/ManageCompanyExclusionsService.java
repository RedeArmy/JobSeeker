package com.usac.jobseeker.cv.application.usecase.managecompanyexclusions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.CompanyRegistryPort;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Como la otra lista de
 * exclusión, no avanza la versión del perfil; ni el log ni la métrica llevan la empresa.
 */
public class ManageCompanyExclusionsService implements ManageCompanyExclusionsUseCase {

  private static final String USE_CASE = "manage_company_exclusions";

  private final CompanyExclusionStorePort store;
  private final CandidateChange change;
  private final CompanyRegistryPort registry;
  private final FeatureFlagsPort flags;
  private final Clock clock;

  public ManageCompanyExclusionsService(
      CompanyExclusionStorePort store,
      CandidateChange change,
      CompanyRegistryPort registry,
      FeatureFlagsPort flags,
      Clock clock) {
    this.registry = Objects.requireNonNull(registry, "registry");
    this.store = Objects.requireNonNull(store, "store");
    this.change = Objects.requireNonNull(change, "change");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public List<CompanyExclusion> list(AccountId candidate) {
    return store.list(profileOf(candidate).id());
  }

  @Override
  @Transactional
  public List<CompanyExclusion> add(AccountId candidate, String companyName) {
    CandidateProfile profile = profileOf(candidate);
    String name = companyName == null ? "" : companyName.strip().replaceAll("\\s+", " ");
    if (name.length() < 2 || name.length() > CompanyExclusion.MAX_NAME) {
      throw invalid("INVALID");
    }
    if (store.list(profile.id()).size() >= CompanyExclusion.MAX_PER_CANDIDATE) {
      throw invalid("TOO_MANY");
    }
    String key = registry.keyOf(name).orElseThrow(() -> invalid("INVALID"));
    if (!store.insert(
        profile.id(), new CompanyExclusion(UUID.randomUUID(), name, clock.instant()), key)) {
      throw new AlreadyExistsException();
    }
    return store.list(profile.id());
  }

  @Override
  @Transactional
  public List<CompanyExclusion> remove(AccountId candidate, UUID id) {
    CandidateProfile profile = profileOf(candidate);
    if (!store.delete(profile.id(), id)) {
      throw new NotFoundException();
    }
    return store.list(profile.id());
  }

  private CandidateProfile profileOf(AccountId candidate) {
    if (!flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, candidate)) {
      throw new NotFoundException();
    }
    change.requireCandidate(USE_CASE, candidate);
    return change.requireProfile(USE_CASE, candidate);
  }

  private static ValidationFailedException invalid(String code) {
    return new ValidationFailedException(List.of(new FieldViolation("companyName", code)));
  }
}
