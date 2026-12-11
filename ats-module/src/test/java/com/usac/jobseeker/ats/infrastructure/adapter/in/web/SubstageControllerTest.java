package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesQuery;
import com.usac.jobseeker.ats.application.usecase.listsubstages.SubstageBoard;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesCommand;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El controlador de los estados internos solo traduce: el reclutador sale del token. */
class SubstageControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final UUID substage = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private final PipelineSubstage shown =
      new PipelineSubstage(substage, job, PipelineStage.OFFER, "Pendiente", 2, Instant.EPOCH);

  private final SubstageController controller =
      new SubstageController(
          command -> {
            received.add(command);
            return List.of(shown);
          },
          query -> {
            received.add(query);
            return new SubstageBoard(List.of(shown), Map.of(UUID.randomUUID(), substage));
          });

  @Test
  void theBoardCarriesTheStatesAndTheLabelOfEachApplication() {
    var board = controller.board(principal, job.toString());

    assertThat(board.substages())
        .singleElement()
        .isEqualTo(new SubstageController.Item(substage, "OFFER", "Pendiente", 2));
    assertThat(board.assignments()).singleElement().extracting("substageId").isEqualTo(substage);
    assertThat(received)
        .singleElement()
        .isEqualTo(
            new ListSubstagesQuery(
                new com.usac.jobseeker.common.domain.model.AccountId(caller), job));
  }

  @Test
  void everyWriteSendsTheCallerFromTheTokenAndTheIdsFromThePath() {
    var who = new com.usac.jobseeker.common.domain.model.AccountId(caller);

    controller.add(principal, job.toString(), new PipelineRequests.Substage(" offer ", "Nuevo"));
    controller.rename(
        principal,
        job.toString(),
        substage.toString(),
        new PipelineRequests.Substage(null, "Otro"));
    controller.reorder(
        principal, job.toString(), new PipelineRequests.SubstageOrder("OFFER", List.of(substage)));
    List<SubstageController.Item> left =
        controller.remove(principal, job.toString(), substage.toString());

    assertThat(received)
        .containsExactly(
            new ManageSubstagesCommand.Add(who, job, PipelineStage.OFFER, "Nuevo"),
            new ManageSubstagesCommand.Rename(who, job, substage, "Otro"),
            new ManageSubstagesCommand.Reorder(who, job, PipelineStage.OFFER, List.of(substage)),
            new ManageSubstagesCommand.Remove(who, job, substage));
    assertThat(left).hasSize(1);
  }

  @Test
  void aBadColumnIsAFieldErrorAndABadIdentifierIsNotFound() {
    for (String bad : new String[] {null, " ", "FINAL"}) {
      var jobId = job.toString();
      var substage2 = new PipelineRequests.Substage(bad, "x");
      assertThatThrownBy(() -> controller.add(principal, jobId, substage2))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThatThrownBy(() -> controller.board(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
    assertThat(received).isEmpty();
  }
}
