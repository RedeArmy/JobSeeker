package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La cuota usa la disponibilidad que `cv` deja ver a ese reclutador (BR-VIS-06). */
class CvContactAvailabilityTest {

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final AccountId recruiter = new AccountId(UUID.randomUUID());

  private boolean isUnavailable(String visible) {
    return new CvContactAvailability(
            query -> {
              assertThat(query.candidate()).isEqualTo(candidate);
              assertThat(query.viewer()).isEqualTo(recruiter);
              return visible;
            })
        .isUnavailable(candidate, recruiter);
  }

  @Test
  void onlyAVisibleUnavailableStateCounts() {
    assertThat(isUnavailable("UNAVAILABLE")).isTrue();
    assertThat(isUnavailable("UNSET")).isFalse();
    assertThat(isUnavailable("ACTIVELY_LOOKING")).isFalse();
  }
}
