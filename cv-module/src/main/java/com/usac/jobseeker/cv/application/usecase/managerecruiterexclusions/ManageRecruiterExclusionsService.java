package com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ManageRecruiterExclusionsService implements ManageRecruiterExclusionsUseCase {

  private final RecruiterExclusionStorePort store;
  private final RecruiterCapabilityPort recruiters;
  private final FeatureFlagsPort flags;
  private final Clock clock;

  public ManageRecruiterExclusionsService(
      RecruiterExclusionStorePort store,
      RecruiterCapabilityPort recruiters,
      FeatureFlagsPort flags,
      Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.recruiters = Objects.requireNonNull(recruiters, "recruiters");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public List<RecruiterExclusion> list(AccountId recruiter) {
    require(recruiter);
    return store.list(recruiter);
  }

  @Override
  @Transactional
  public void add(AccountId recruiter, UUID candidateProfileId) {
    require(recruiter);
    AccountId owner = store.ownerOf(candidateProfileId).orElseThrow(NotFoundException::new);
    if (owner.equals(recruiter)) {
      throw invalid("SELF_EXCLUSION");
    }
    if (store.count(recruiter) >= RecruiterExclusion.MAX_PER_RECRUITER) {
      throw invalid("TOO_MANY");
    }
    store.insert(recruiter, new RecruiterExclusion(candidateProfileId, clock.instant()));
  }

  @Override
  @Transactional
  public void remove(AccountId recruiter, UUID candidateProfileId) {
    require(recruiter);
    if (!store.delete(recruiter, candidateProfileId)) {
      throw new NotFoundException();
    }
  }

  private void require(AccountId recruiter) {
    if (!flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter)) {
      throw new NotFoundException();
    }
    if (!recruiters.isRecruiter(recruiter)) {
      throw new ForbiddenCapabilityException();
    }
  }

  private static ValidationFailedException invalid(String code) {
    return new ValidationFailedException(List.of(new FieldViolation("candidateProfileId", code)));
  }
}
