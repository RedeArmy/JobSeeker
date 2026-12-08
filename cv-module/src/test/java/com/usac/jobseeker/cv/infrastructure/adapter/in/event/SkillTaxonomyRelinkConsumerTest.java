package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsCommand;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkedBatch;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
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
    List<RelinkCandidateSkillsCommand> asked = new ArrayList<>();
    var consumer =
        new SkillTaxonomyRelinkConsumer(
            command -> {
              asked.add(command);
              return switch (asked.size()) {
                case 1 -> new RelinkedBatch(first, 2, 1);
                case 2 -> new RelinkedBatch(second, 2, 0);
                default -> new RelinkedBatch(null, 0, 0);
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
        .extracting(RelinkCandidateSkillsCommand::after)
        .containsExactly(null, first, second);
    assertThat(consumer.handles(SkillTaxonomyImported.EVENT_TYPE)).isTrue();
    assertThat(consumer.handles("profile.updated")).isFalse();
    assertThat(consumer.name()).isEqualTo("cv-relink-candidate-skills");
    assertThatThrownBy(() -> new RelinkCandidateSkillsCommand(null, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
