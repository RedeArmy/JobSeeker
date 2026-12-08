package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkedRequirements;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SkillTaxonomyRelinkConsumerTest {

  // Sigue pidiendo tandas desde la última fila mientras vengan llenas.
  @Test
  void walksBatchesUntilOneComesShort() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    List<RelinkJobRequirementsCommand> asked = new ArrayList<>();
    var consumer =
        new SkillTaxonomyRelinkConsumer(
            command -> {
              asked.add(command);
              return switch (asked.size()) {
                case 1 -> new RelinkedRequirements(first, 2, 1);
                case 2 -> new RelinkedRequirements(second, 2, 0);
                default -> new RelinkedRequirements(null, 0, 0);
              };
            },
            2);
    UUID importId = UUID.randomUUID();

    consumer.consume(
        new OutboxEvent(
            UUID.randomUUID(),
            SkillTaxonomyImported.AGGREGATE_TYPE,
            importId,
            1,
            SkillTaxonomyImported.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            SkillTaxonomyImported.payload(importId, "v1.2.1"),
            null));

    assertThat(asked)
        .extracting(RelinkJobRequirementsCommand::after)
        .containsExactly(null, first, second);
    assertThat(consumer.handles(SkillTaxonomyImported.EVENT_TYPE)).isTrue();
    assertThat(consumer.handles("profile.updated")).isFalse();
    assertThat(consumer.name()).isEqualTo("job-relink-requirements");
    assertThatThrownBy(() -> new RelinkJobRequirementsCommand(null, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
