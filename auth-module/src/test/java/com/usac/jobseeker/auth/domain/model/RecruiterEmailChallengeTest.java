package com.usac.jobseeker.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecruiterEmailChallengeTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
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

  @Test
  void theAddressMustDisappearOnceSentOrFinished() {
    assertThatThrownBy(
            () ->
                new RecruiterEmailChallenge(
                    UUID.randomUUID(),
                    account,
                    UUID.randomUUID(),
                    "ana@acme.com",
                    RecruiterEmailChallenge.Status.CONFIRMED,
                    null,
                    NOW,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new RecruiterEmailChallenge(
                    UUID.randomUUID(),
                    account,
                    UUID.randomUUID(),
                    "ana@acme.com",
                    RecruiterEmailChallenge.Status.PENDING,
                    NOW,
                    NOW,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new RecruiterEmailChallenge(
                    UUID.randomUUID(),
                    account,
                    UUID.randomUUID(),
                    null,
                    RecruiterEmailChallenge.Status.PENDING,
                    null,
                    NOW,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
