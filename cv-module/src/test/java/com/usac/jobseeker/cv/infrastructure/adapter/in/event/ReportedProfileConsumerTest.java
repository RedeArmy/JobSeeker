package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportedProfileConsumerTest {

  private final List<UUID> hidden = new ArrayList<>();
  private final ReportedProfileConsumer consumer =
      new ReportedProfileConsumer(
          id -> {
            hidden.add(id);
            return true;
          });

  private static OutboxEvent event(String payload) {
    return new OutboxEvent(
        UUID.randomUUID(),
        "ABUSE_REPORT",
        UUID.randomUUID(),
        1,
        "moderation.report_actioned",
        1,
        payload,
        "t");
  }

  @Test
  void itHandlesOnlyTheActionedEvent() {
    assertThat(consumer.name()).isEqualTo("cv-hide-reported-profile");
    assertThat(consumer.handles("moderation.report_actioned")).isTrue();
    assertThat(consumer.handles("moderation.report_dismissed")).isFalse();
  }

  @Test
  void itHidesOnlyAProfileTarget() {
    UUID profile = UUID.randomUUID();

    consumer.consume(event("{\"targetKind\":\"PROFILE\",\"targetId\":\"" + profile + "\"}"));
    consumer.consume(
        event("{\"targetKind\":\"JOB_POSTING\",\"targetId\":\"" + UUID.randomUUID() + "\"}"));

    assertThat(hidden).containsExactly(profile);
  }

  @Test
  void aBrokenPayloadHidesNothing() {
    consumer.consume(event("{\"targetKind\":\"PROFILE\",\"targetId\":\"no-uuid\"}"));
    consumer.consume(event("{no es json"));

    assertThat(hidden).isEmpty();
  }
}
