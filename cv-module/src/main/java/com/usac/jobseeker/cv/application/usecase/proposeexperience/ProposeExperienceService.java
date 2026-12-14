package com.usac.jobseeker.cv.application.usecase.proposeexperience;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.cv.application.support.ExperienceProposalStorePort;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ProposeExperienceService implements ProposeExperienceUseCase {

  private final ExperienceProposalStorePort proposals;
  private final FeatureFlagsPort flags;
  private final Clock clock;

  public ProposeExperienceService(
      ExperienceProposalStorePort proposals, FeatureFlagsPort flags, Clock clock) {
    this.proposals = Objects.requireNonNull(proposals, "proposals");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void propose(ProposeExperienceCommand c) {
    if (!flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, c.candidate())) {
      return;
    }
    proposals.insertIfAbsent(
        new ExperienceProposal(
            UUID.randomUUID(),
            c.candidate(),
            c.applicationId(),
            c.title(),
            c.company(),
            "Puesto obtenido a través de JobSeeker: " + c.title() + ".",
            c.hiredOn()),
        clock.instant());
  }

  @Override
  @Transactional
  public void withdraw(UUID applicationId) {
    proposals.deletePending(applicationId);
  }
}
