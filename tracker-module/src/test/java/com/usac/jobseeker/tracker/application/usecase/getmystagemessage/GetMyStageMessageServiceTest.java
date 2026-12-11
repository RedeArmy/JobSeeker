package com.usac.jobseeker.tracker.application.usecase.getmystagemessage;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetMyStageMessageServiceTest {

  private final List<String> metrics = new ArrayList<>();
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID application = UUID.randomUUID();

  @Test
  void itReturnsTheMessageOrNothingAndCountsBoth() {
    var found =
        new GetMyStageMessageService(
            (who, id) ->
                who.equals(candidate) && id.equals(application)
                    ? Optional.of("Hola")
                    : Optional.empty(),
            (u, o) -> metrics.add(o));

    assertThat(found.execute(new GetMyStageMessageQuery(candidate, application))).contains("Hola");
    assertThat(
            found.execute(
                new GetMyStageMessageQuery(new AccountId(UUID.randomUUID()), application)))
        .isEmpty();
    assertThat(metrics).containsExactly("found", "none");
  }
}
