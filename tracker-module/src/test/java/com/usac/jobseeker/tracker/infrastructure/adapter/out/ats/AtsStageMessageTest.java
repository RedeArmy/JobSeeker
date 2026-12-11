package com.usac.jobseeker.tracker.infrastructure.adapter.out.ats;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageQuery;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AtsStageMessageTest {

  @Test
  void itAsksAtsForTheMessageOfTheCandidatesOwnApplication() {
    List<GetStageMessageQuery> asked = new ArrayList<>();
    var adapter =
        new AtsStageMessage(
            query -> {
              asked.add(query);
              return Optional.of("Hola");
            });
    var candidate = new AccountId(UUID.randomUUID());
    UUID application = UUID.randomUUID();

    assertThat(adapter.of(candidate, application)).contains("Hola");
    assertThat(asked).containsExactly(new GetStageMessageQuery(candidate, application));
  }
}
