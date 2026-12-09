package com.usac.jobseeker.app.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.app.infrastructure.ratelimit.RateLimitProperties.KeyKind;
import com.usac.jobseeker.app.infrastructure.ratelimit.RateLimitProperties.Policy;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** TD-068: el respaldo en memoria limita por clave y política, y su memoria está acotada. */
class LocalFallbackLimiterTest {

  private static final Policy THREE = new Policy(3, 3, Duration.ofHours(1), KeyKind.ACCOUNT, true);

  private final LocalFallbackLimiter limiter = new LocalFallbackLimiter();

  @Test
  void allowsTheCapacityAndThenRejectsWithARetryAfter() {
    for (int i = 0; i < 3; i++) {
      assertThat(limiter.tryConsume("upload", THREE, "a").allowed()).isTrue();
    }

    RateLimitDecision rejected = limiter.tryConsume("upload", THREE, "a");

    assertThat(rejected.allowed()).isFalse();
    assertThat(rejected.retryAfterSeconds()).isPositive();
    assertThat(rejected.limit()).isEqualTo(3);
  }

  @Test
  void eachKeyAndEachPolicyHasItsOwnBucket() {
    for (int i = 0; i < 3; i++) {
      limiter.tryConsume("upload", THREE, "a");
    }

    assertThat(limiter.tryConsume("upload", THREE, "b").allowed()).as("otra cuenta").isTrue();
    assertThat(limiter.tryConsume("search", THREE, "a").allowed()).as("otra política").isTrue();
  }

  @Test
  void memoryIsBoundedWhenManyKeysArrive() {
    for (int i = 0; i < LocalFallbackLimiter.MAX_BUCKETS + 500; i++) {
      limiter.tryConsume("login", THREE, "ip-" + i);
    }

    assertThat(limiter.bucketCount()).isEqualTo(LocalFallbackLimiter.MAX_BUCKETS);
  }
}
