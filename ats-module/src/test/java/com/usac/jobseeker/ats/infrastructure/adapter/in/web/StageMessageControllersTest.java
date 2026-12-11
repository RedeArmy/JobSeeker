package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesQuery;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesCommand;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class StageMessageControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId who = new AccountId(caller);
  private final UUID job = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private RuntimeException failure;

  private Map<PipelineStage, String> current() {
    Map<PipelineStage, String> map = new EnumMap<>(PipelineStage.class);
    map.put(PipelineStage.REVIEW, "Revisamos tu CV");
    return map;
  }

  private final StageMessageController api =
      new StageMessageController(
          command -> {
            received.add(command);
            return current();
          },
          query -> {
            received.add(query);
            return current();
          });

  private final StageMessageScreenController screen =
      new StageMessageScreenController(
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return current();
          },
          query -> current());

  @Test
  void theApiNamesTheColumnsAndSendsTheCallerFromTheToken() {
    assertThat(api.messages(principal, job.toString()))
        .containsExactly(Map.entry("REVIEW", "Revisamos tu CV"));
    api.set(principal, job.toString(), " offer ", new StageMessageController.Body("x"));
    api.clear(principal, job.toString(), "NEW");

    assertThat(received)
        .containsExactly(
            new ListStageMessagesQuery(who, job),
            new ManageStageMessagesCommand.Set(who, job, PipelineStage.OFFER, "x"),
            new ManageStageMessagesCommand.Clear(who, job, PipelineStage.NEW));
    var jobId = job.toString();
    var body2 = new StageMessageController.Body("x");
    assertThatThrownBy(() -> api.set(principal, jobId, "FINAL", body2))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.messages(principal, "x")).isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenListsEveryColumnWithItsMessageAndSavesOrClears() {
    var model = new ExtendedModelMap();

    assertThat(screen.messages(principal, job.toString(), model))
        .isEqualTo("ats/stage-messages :: section");
    @SuppressWarnings("unchecked")
    var rows = (List<StageMessageScreenController.Row>) model.get("rows");
    assertThat(rows)
        .extracting(StageMessageScreenController.Row::title)
        .containsExactly("Recibida", "En revisión", "Entrevista", "Oferta");
    assertThat(rows.get(1).body()).isEqualTo("Revisamos tu CV");
    assertThat(rows.get(0).body()).isEmpty();

    screen.save(principal, job.toString(), "REVIEW", "Hola", model);
    assertThat(model).containsEntry("notice", "Guardado.");
    screen.save(principal, job.toString(), "review", "   ", model);
    assertThat(received)
        .containsExactly(
            new ManageStageMessagesCommand.Set(who, job, PipelineStage.REVIEW, "Hola"),
            new ManageStageMessagesCommand.Clear(who, job, PipelineStage.REVIEW));
  }

  @Test
  void anInvalidTextComesBackInTheSameSectionAndABadColumnIsNotFound() {
    failure = new ValidationFailedException(List.of(new FieldViolation("body", "TOO_LONG")));
    var model = new ExtendedModelMap();

    assertThat(screen.save(principal, job.toString(), "NEW", "x", model))
        .isEqualTo("ats/stage-messages :: section");
    assertThat((String) model.get("error")).contains("500");
    assertThat(model.get("notice")).isNull();
    var jobId2 = job.toString();
    assertThatThrownBy(() -> screen.save(principal, jobId2, "FINAL", "x", model))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> screen.messages(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aNullMessageClearsTheColumnLikeABlankOne() {
    var model = new ExtendedModelMap();

    screen.save(principal, job.toString(), "NEW", null, model);

    assertThat(received)
        .containsExactly(new ManageStageMessagesCommand.Clear(who, job, PipelineStage.NEW));
  }
}
