package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.usecase.getmystagemessage.GetMyStageMessageQuery;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** El mensaje del reclutador para mi columna, por la API y por la pantalla. */
class MyStageMessageControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID application = UUID.randomUUID();
  private final List<GetMyStageMessageQuery> received = new ArrayList<>();
  private Optional<String> answer = Optional.of("Te escribiremos pronto");

  private final MyStageMessageController api =
      new MyStageMessageController(
          query -> {
            received.add(query);
            return answer;
          });
  private final MyStageMessageScreenController screen =
      new MyStageMessageScreenController(
          query -> {
            received.add(query);
            return answer;
          });

  @Test
  void theCandidateComesFromTheTokenAndTheMessageIsNullWhenThereIsNone() {
    assertThat(api.message(principal, application.toString()).message())
        .isEqualTo("Te escribiremos pronto");
    answer = Optional.empty();
    assertThat(api.message(principal, application.toString()).message()).isNull();

    assertThat(received)
        .containsOnly(new GetMyStageMessageQuery(new AccountId(caller), application));
    assertThatThrownBy(() -> api.message(principal, "x")).isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenPutsTheMessageInTheModelAsPlainText() {
    var model = new ExtendedModelMap();

    assertThat(screen.message(principal, application.toString(), model))
        .isEqualTo("tracker/stage-message :: section");
    assertThat(model).containsEntry("message", "Te escribiremos pronto");
    answer = Optional.empty();
    var empty = new ExtendedModelMap();
    screen.message(principal, application.toString(), empty);
    assertThat(empty.get("message")).isNull();
    assertThatThrownBy(() -> screen.message(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
  }
}
