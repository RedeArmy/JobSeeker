package com.usac.jobseeker.cv.application.usecase.getcontactrestrictions;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * ADR-0035: en `PILOT`, lo que se le prometió al candidato rige aunque el reclutador esté fuera.
 */
class GetContactRestrictionsServiceTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId inPilot = new AccountId(UUID.randomUUID());
  private final AccountId outside = new AccountId(UUID.randomUUID());

  private final ContactRestrictionsPort restrictions =
      new ContactRestrictionsPort() {
        @Override
        public Set<AccountId> whoExcludedCompany(Collection<String> nameKeys) {
          return Set.of();
        }

        @Override
        public Set<AccountId> excludedByRecruiter(AccountId of) {
          return Set.of();
        }

        @Override
        public Set<AccountId> whoExcludedAccount(AccountId of) {
          return Set.of(inPilot, outside);
        }

        @Override
        public Set<AccountId> employedAt(UUID companyId, LocalDate today) {
          return Set.of();
        }
      };

  private GetContactRestrictionsService service(Set<AccountId> flagged) {
    var flags =
        new FeatureFlagsPort() {
          @Override
          public boolean isEnabled(String flag) {
            return false;
          }

          @Override
          public boolean isEnabledFor(String flag, AccountId account) {
            return flagged.contains(account);
          }
        };
    return new GetContactRestrictionsService(
        restrictions, of -> Optional.empty(), flags, Clock.systemUTC());
  }

  @Test
  void theExclusionOfACandidateInThePilotHoldsForARecruiterOutsideIt() {
    assertThat(service(Set.of(inPilot)).execute(recruiter)).containsExactly(inPilot);
  }

  @Test
  void withTheFlagOffForEveryoneNothingChanges() {
    assertThat(service(Set.of()).execute(recruiter)).isEmpty();
  }
}
