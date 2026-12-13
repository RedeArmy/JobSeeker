package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersCommand;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkedBatch;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmployerRelinkConsumerTest {

  // Sigue pidiendo tandas desde la última fila mientras vengan llenas, y atiende solo su evento.
  @Test
  void walksBatchesUntilOneComesShortAndHandlesOnlyItsEvent() {
    UUID first = UUID.randomUUID();
    List<RelinkExperienceEmployersCommand> asked = new ArrayList<>();
    var consumer =
        new EmployerRelinkConsumer(
            "cv-relink-employers-on-alias",
            "company.aliases_changed",
            command -> {
              asked.add(command);
              return asked.size() == 1
                  ? new RelinkedBatch(first, 2, 1)
                  : new RelinkedBatch(null, 1, 0);
            },
            2);
    UUID company = UUID.randomUUID();

    consumer.consume(
        new OutboxEvent(
            UUID.randomUUID(),
            "company",
            company,
            1,
            "company.aliases_changed",
            OutboxEvent.FIRST_EVENT_VERSION,
            "{\"companyId\":\"" + company + "\"}",
            null));

    assertThat(asked)
        .extracting(RelinkExperienceEmployersCommand::after)
        .containsExactly(null, first);
    assertThat(consumer.handles("company.aliases_changed")).isTrue();
    assertThat(consumer.handles("company.member_joined")).isFalse();
    assertThat(consumer.name()).isEqualTo("cv-relink-employers-on-alias");
  }
}
