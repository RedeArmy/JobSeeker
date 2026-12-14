package com.usac.jobseeker.cv.application.usecase.proposeexperience;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ExperienceProposalStorePort;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProposeExperienceServiceTest {

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final List<ExperienceProposal> added = new ArrayList<>();
  private final List<UUID> deleted = new ArrayList<>();
  private boolean discovery;

  private final ExperienceProposalStorePort store =
      new ExperienceProposalStorePort() {
        @Override
        public void insertIfAbsent(ExperienceProposal proposal, Instant now) {
          added.add(proposal);
        }

        @Override
        public List<ExperienceProposal> pending(AccountId account) {
          return List.of();
        }

        @Override
        public Optional<ExperienceProposal> findPending(AccountId account, UUID id) {
          return Optional.empty();
        }

        @Override
        public boolean decide(UUID id, boolean accepted, Instant now) {
          return false;
        }

        @Override
        public void deletePending(UUID applicationId) {
          deleted.add(applicationId);
        }
      };

  private final ProposeExperienceService service =
      new ProposeExperienceService(
          store,
          new FeatureFlagsPort() {
            @Override
            public boolean isEnabled(String flag) {
              return discovery;
            }

            @Override
            public boolean isEnabledFor(String flag, AccountId account) {
              return discovery;
            }
          },
          Clock.systemUTC());

  @Test
  void itProposesOnlyWithTheFlagAndAlwaysWithdraws() {
    var command =
        new ProposeExperienceCommand(
            candidate, UUID.randomUUID(), "Backend", "Acme", LocalDate.of(2026, 12, 1));

    service.propose(command);
    assertThat(added).isEmpty();

    discovery = true;
    service.propose(command);
    service.withdraw(command.applicationId());

    assertThat(added)
        .singleElement()
        .satisfies(p -> assertThat(p.description()).contains("Backend"));
    assertThat(deleted).containsExactly(command.applicationId());
  }
}
