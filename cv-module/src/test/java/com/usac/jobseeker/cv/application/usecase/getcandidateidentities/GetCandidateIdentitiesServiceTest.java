package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-DISC-01: el nombre solo sale de quien también tiene encendido el descubrimiento. */
class GetCandidateIdentitiesServiceTest {

  private final AccountId inPilot = new AccountId(UUID.randomUUID());
  private final AccountId outside = new AccountId(UUID.randomUUID());

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return account.equals(inPilot);
        }
      };

  @Test
  void aCandidateOutsideThePilotStaysAnonymous() {
    UUID shown = UUID.randomUUID();
    UUID anonymous = UUID.randomUUID();
    CandidateIdentity identity = new CandidateIdentity("Ana", null, null, List.of(), List.of());
    var service =
        new GetCandidateIdentitiesService(
            ids ->
                Map.of(
                    shown, new CandidateIdentityReadPort.Found(inPilot, identity),
                    anonymous, new CandidateIdentityReadPort.Found(outside, identity)),
            flags);

    assertThat(service.execute(List.of(shown, anonymous))).isEqualTo(Map.of(shown, identity));
  }
}
