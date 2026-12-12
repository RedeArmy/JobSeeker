package com.usac.jobseeker.auth.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuthPropertiesVerificationTest {

  private static AuthProperties.Verification of(int max, Duration validity, int perDay, int batch) {
    return new AuthProperties.Verification(List.of("gmail.com"), max, validity, perDay, batch);
  }

  @Test
  void validValuesAreKeptAndTheGenericListIsCopied() {
    var verification = of(5, Duration.ofHours(24), 5, 100);

    assertThat(verification.genericDomains()).containsExactly("gmail.com");
    assertThat(verification.maxEndorsements()).isEqualTo(5);
  }

  @Test
  void everyLimitMustBePositive() {
    var day = Duration.ofHours(24);

    assertThatThrownBy(() -> of(0, day, 5, 100)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> of(5, day, 0, 100)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> of(5, day, 5, 0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theValidityMustBePositive() {
    var zero = Duration.ZERO;
    var negative = Duration.ofHours(-1);

    assertThatThrownBy(() -> of(5, zero, 5, 100)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> of(5, negative, 5, 100)).isInstanceOf(IllegalArgumentException.class);
  }
}
