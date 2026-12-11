package com.usac.jobseeker.cv.application.usecase.hidereportedprofile;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-087: retirar un perfil denunciado, una sola vez y avisando a `matching`. */
class HideReportedProfileServiceTest {

  private final InMemoryProfileModeration moderation = new InMemoryProfileModeration();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final UUID profile = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();
  private final HideReportedProfileService service =
      new HideReportedProfileService(
          moderation,
          events::add,
          (u, o) -> metrics.add(o),
          UUID::randomUUID,
          Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC));

  @Test
  void hidingPublishesTheDiscoverabilityEventWithOnlyIdentifiers() {
    moderation.existing.put(profile, new ProfileModerationStorePort.Hidden(account, 4));

    assertThat(service.execute(profile)).isTrue();

    assertThat(moderation.hidden).containsExactly(profile);
    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("candidate.discoverability_changed");
              assertThat(e.aggregateId()).isEqualTo(profile);
              assertThat(e.aggregateVersion()).isEqualTo(4);
              assertThat(e.payload()).contains(account.toString()).doesNotContain("moderation");
            });
    assertThat(metrics).containsExactly("hidden");
  }

  // Idempotente: una segunda orden, o un perfil que no existe, no vuelve a avisar a nadie.
  @Test
  void repeatingTheOrderOrAnUnknownProfileDoesNothing() {
    moderation.existing.put(profile, new ProfileModerationStorePort.Hidden(account, 4));
    service.execute(profile);
    events.clear();

    assertThat(service.execute(profile)).isFalse();
    assertThat(service.execute(UUID.randomUUID())).isFalse();

    assertThat(events).isEmpty();
    assertThat(metrics).containsExactly("hidden", "nothing", "nothing");
  }
}
