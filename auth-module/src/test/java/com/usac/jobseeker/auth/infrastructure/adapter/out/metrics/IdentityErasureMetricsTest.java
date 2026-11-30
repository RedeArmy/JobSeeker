package com.usac.jobseeker.auth.infrastructure.adapter.out.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcAccountDeletionRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Los medidores de borrados pendientes leen el estado guardado (BR-DATA-06). */
class IdentityErasureMetricsTest {

  private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private int reads;

  private AccountDeletionStorePort store(long count, Instant oldest) {
    return new JdbcAccountDeletionRepository(
        JdbcClient.create(AuthPostgres.dataSource()), id -> {}) {
      @Override
      public PendingErasures pendingErasures() {
        reads++;
        return new PendingErasures(count, oldest);
      }
    };
  }

  @Test
  void theCountAndTheAgeOfTheOldestArePublishedFromOneRead() {
    var meters = new SimpleMeterRegistry();
    new IdentityErasureMetrics(store(3, NOW.minusSeconds(7200)), clock).bindTo(meters);

    assertThat(meters.get(IdentityErasureMetrics.PENDING).gauge().value()).isEqualTo(3);
    assertThat(meters.get(IdentityErasureMetrics.OLDEST_AGE).gauge().value()).isEqualTo(7200);
    assertThat(reads).isOne();
  }

  @Test
  void withNothingPendingBothAreZero() {
    var meters = new SimpleMeterRegistry();
    new IdentityErasureMetrics(store(0, null), clock).bindTo(meters);

    assertThat(meters.get(IdentityErasureMetrics.PENDING).gauge().value()).isZero();
    assertThat(meters.get(IdentityErasureMetrics.OLDEST_AGE).gauge().value()).isZero();
  }
}
