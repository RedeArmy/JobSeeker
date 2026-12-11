package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BulkApplicationsControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final UUID application = UUID.randomUUID();
  private final List<BulkChangeApplicationsCommand> received = new ArrayList<>();
  private final BulkApplicationsController controller =
      new BulkApplicationsController(
          command -> {
            received.add(command);
            return List.of(
                new BulkChangeApplicationsUseCase.Outcome(
                    application, BulkChangeApplicationsUseCase.Result.OK));
          });

  private static List<BulkApplicationsController.Item> items(UUID id) {
    return List.of(new BulkApplicationsController.Item(id, 2L));
  }

  @Test
  void movingAndRejectingTranslateTheBodyAndReturnEachOutcome() {
    var moved =
        controller.change(
            principal,
            job.toString(),
            new BulkApplicationsController.Request(" move ", "offer", null, items(application)));
    controller.change(
        principal,
        job.toString(),
        new BulkApplicationsController.Request("REJECT", null, "not_a_fit", items(application)));

    assertThat(moved).singleElement().satisfies(o -> assertThat(o.result()).isEqualTo("OK"));
    var who = new AccountId(caller);
    assertThat(received)
        .containsExactly(
            new BulkChangeApplicationsCommand(
                who,
                job,
                new BulkChangeApplicationsCommand.Action.Move(PipelineStage.OFFER),
                List.of(new BulkChangeApplicationsCommand.Item(application, 2))),
            new BulkChangeApplicationsCommand(
                who,
                job,
                new BulkChangeApplicationsCommand.Action.Reject(RejectionReason.NOT_A_FIT),
                List.of(new BulkChangeApplicationsCommand.Item(application, 2))));
  }

  @Test
  void aBadActionStageReasonOrItemIsAFieldErrorAndABadJobIsNotFound() {
    for (var bad :
        List.of(
            new BulkApplicationsController.Request(null, "NEW", null, items(application)),
            new BulkApplicationsController.Request("DELETE", "NEW", null, items(application)),
            new BulkApplicationsController.Request("MOVE", null, null, items(application)),
            new BulkApplicationsController.Request("MOVE", "FINAL", null, items(application)),
            new BulkApplicationsController.Request("REJECT", null, "raro", items(application)),
            new BulkApplicationsController.Request(
                "MOVE", "NEW", null, List.of(new BulkApplicationsController.Item(null, 1L))),
            new BulkApplicationsController.Request(
                "MOVE",
                "NEW",
                null,
                List.of(new BulkApplicationsController.Item(application, null))))) {
      assertThatThrownBy(() -> controller.change(principal, job.toString(), bad))
          .isInstanceOf(ValidationFailedException.class);
    }
    // Sin elementos el controlador no decide: el caso de uso lo rechaza con su tope.
    controller.change(
        principal,
        job.toString(),
        new BulkApplicationsController.Request("MOVE", "NEW", null, null));
    assertThat(received).singleElement().satisfies(c -> assertThat(c.items()).isEmpty());
    assertThatThrownBy(
            () ->
                controller.change(
                    principal,
                    "x",
                    new BulkApplicationsController.Request(
                        "MOVE", "NEW", null, items(application))))
        .isInstanceOf(NotFoundException.class);
  }

  // Un elemento sin datos o una acción con texto en blanco se rechazan antes de llegar al caso de
  // uso.
  @Test
  void aNullItemOrABlankStageIsAFieldError() {
    var withNullItem =
        new BulkApplicationsController.Request(
            "MOVE", "NEW", null, java.util.Arrays.asList((BulkApplicationsController.Item) null));

    assertThatThrownBy(() -> controller.change(principal, job.toString(), withNullItem))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () ->
                controller.change(
                    principal,
                    job.toString(),
                    new BulkApplicationsController.Request("MOVE", "  ", null, items(application))))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(received).isEmpty();
  }
}
