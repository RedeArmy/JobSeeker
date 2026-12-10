package com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort;
import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-080: la purga corta por la retención, trabaja por tandas y se detiene al agotar lo viejo. */
class PurgeNotificationDeliveriesServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final List<String> metrics = new ArrayList<>();
  private final FakeDeliveries deliveries = new FakeDeliveries();

  private PurgeNotificationDeliveriesService service(int batchSize, int maxBatches) {
    return new PurgeNotificationDeliveriesService(
        deliveries,
        (useCase, outcome) -> metrics.add(outcome),
        clock,
        Duration.ofDays(90),
        batchSize,
        maxBatches);
  }

  @Test
  void itCutsAtTheRetentionAndStopsWhenABatchComesBackShort() {
    deliveries.remaining = 25;

    assertThat(service(10, 50).execute()).isEqualTo(25);

    assertThat(deliveries.cutoffs).containsOnly(NOW.minus(Duration.ofDays(90)));
    assertThat(deliveries.calls).as("10 + 10 + 5").isEqualTo(3);
    assertThat(metrics).containsExactly("purged");
  }

  @Test
  void itDoesNotLoopForeverWhenThereIsMoreThanOnePassCanTake() {
    deliveries.remaining = 1_000;

    assertThat(service(10, 3).execute()).isEqualTo(30);
    assertThat(deliveries.calls).isEqualTo(3);
  }

  @Test
  void nothingOldReportsNone() {
    assertThat(service(10, 5).execute()).isZero();
    assertThat(metrics).containsExactly("none");
  }

  @Test
  void invalidSettingsAreRejected() {
    assertThatThrownBy(
            () ->
                new PurgeNotificationDeliveriesService(
                    deliveries, (u, o) -> {}, clock, Duration.ZERO, 10, 5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service(0, 5)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service(10, 0)).isInstanceOf(IllegalArgumentException.class);
  }

  private static final class FakeDeliveries implements NotificationDeliveryStorePort {
    int remaining;
    int calls;
    final List<Instant> cutoffs = new ArrayList<>();

    @Override
    public int purgeClosedBefore(Instant cutoff, int limit) {
      calls++;
      cutoffs.add(cutoff);
      int purged = Math.min(remaining, limit);
      remaining -= purged;
      return purged;
    }

    @Override
    public Optional<NoticeToDeliver> findNotice(UUID noticeId) {
      return Optional.empty();
    }

    @Override
    public DeliveryStatus begin(UUID noticeId, Instant now) {
      return DeliveryStatus.PENDING;
    }

    @Override
    public void recordFailedAttempt(UUID noticeId, Instant now) {
      throw new UnsupportedOperationException("la purga no registra intentos");
    }

    @Override
    public void finish(UUID noticeId, DeliveryStatus status, String reason, Instant now) {
      throw new UnsupportedOperationException("la purga no cierra entregas");
    }
  }
}
