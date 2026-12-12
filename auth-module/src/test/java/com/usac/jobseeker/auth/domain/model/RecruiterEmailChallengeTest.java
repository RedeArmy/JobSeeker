package com.usac.jobseeker.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecruiterEmailChallengeTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
  private static final UUID ID = UUID.randomUUID();
  private static final UUID COMPANY = UUID.randomUUID();
  private final AccountId account = new AccountId(UUID.randomUUID());

  @Test
  void anOpenChallengeKeepsTheAddressOnlyUntilItIsSent() {
    var open =
        RecruiterEmailChallenge.open(
            UUID.randomUUID(),
            account,
            UUID.randomUUID(),
            "ana@acme.com",
            NOW,
            NOW.plusSeconds(60));

    assertThat(open.isPending()).isTrue();
    assertThat(open.isLiveAt(NOW)).isTrue();
    assertThat(open.isLiveAt(NOW.plusSeconds(60))).isFalse();
    assertThat(open.toString()).doesNotContain("ana@acme.com");
  }

  private RecruiterEmailChallenge challenge(
      RecruiterEmailChallenge.Status status, String address, Instant sentAt) {
    return new RecruiterEmailChallenge(ID, account, COMPANY, address, status, sentAt, NOW, NOW);
  }

  @Test
  void theAddressMustDisappearOnceSentOrFinished() {
    var confirmedWithAddress = RecruiterEmailChallenge.Status.CONFIRMED;
    var pending = RecruiterEmailChallenge.Status.PENDING;

    assertThatThrownBy(() -> challenge(confirmedWithAddress, "ana@acme.com", null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> challenge(pending, "ana@acme.com", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> challenge(pending, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
