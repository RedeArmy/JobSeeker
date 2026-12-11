package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SavedSearchesErasureConsumerTest {

  private final List<AccountId> erased = new ArrayList<>();
  private final SavedSearchesErasureConsumer consumer =
      new SavedSearchesErasureConsumer(erased::add);

  private static OutboxEvent event(String payload) {
    return new OutboxEvent(
        UUID.randomUUID(), "profile", UUID.randomUUID(), 1, "profile.anonymized", 1, payload, "t");
  }

  @Test
  void itErasesTheSearchesOfTheAnonymizedAccountOnly() {
    UUID account = UUID.randomUUID();

    assertThat(consumer.name()).isEqualTo("job-saved-searches-erasure");
    assertThat(consumer.handles("profile.anonymized")).isTrue();
    assertThat(consumer.handles("profile.updated")).isFalse();
    consumer.consume(event("{\"accountId\":\"" + account + "\"}"));

    assertThat(erased).containsExactly(new AccountId(account));
  }

  @Test
  void aBrokenPayloadErasesNothing() {
    consumer.consume(event("{\"accountId\":\"no-es-uuid\"}"));
    consumer.consume(event("{no es json"));

    assertThat(erased).isEmpty();
  }
}
