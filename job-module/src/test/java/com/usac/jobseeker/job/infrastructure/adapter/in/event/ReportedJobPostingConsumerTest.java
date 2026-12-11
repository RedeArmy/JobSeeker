package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportedJobPostingConsumerTest {

  private final List<JobPostingId> closed = new ArrayList<>();
  private final ReportedJobPostingConsumer consumer =
      new ReportedJobPostingConsumer(
          id -> {
            closed.add(id);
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
    assertThat(consumer.name()).isEqualTo("job-close-reported-posting");
    assertThat(consumer.handles("moderation.report_actioned")).isTrue();
    assertThat(consumer.handles("moderation.report_dismissed")).isFalse();
  }

  @Test
  void itClosesOnlyAJobPostingTarget() {
    UUID job = UUID.randomUUID();

    consumer.consume(event("{\"targetKind\":\"JOB_POSTING\",\"targetId\":\"" + job + "\"}"));
    consumer.consume(
        event("{\"targetKind\":\"PROFILE\",\"targetId\":\"" + UUID.randomUUID() + "\"}"));

    assertThat(closed).containsExactly(new JobPostingId(job));
  }

  @Test
  void aBrokenPayloadClosesNothing() {
    consumer.consume(event("{\"targetKind\":\"JOB_POSTING\",\"targetId\":\"no-uuid\"}"));
    consumer.consume(event("{no es json"));

    assertThat(closed).isEmpty();
  }
}
