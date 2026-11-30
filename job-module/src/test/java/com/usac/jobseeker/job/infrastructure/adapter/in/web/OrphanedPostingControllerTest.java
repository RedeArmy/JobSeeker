package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingCommand;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsUseCase;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El canal del operador solo traduce. */
class OrphanedPostingControllerTest {

  private final Principal principal = UUID.randomUUID()::toString;
  private final List<AssignOrphanedPostingCommand> assigned = new ArrayList<>();
  private final UUID job = UUID.randomUUID();
  private final OrphanedPostingController controller =
      new OrphanedPostingController(
          operator ->
              List.of(
                  new ListOrphanedPostingsUseCase.Orphan(
                      job, "Backend", "CLOSED", UUID.randomUUID(), UUID.randomUUID())),
          assigned::add);

  @Test
  void itListsAndAssignsAndRequiresTheAssignee() {
    UUID assignee = UUID.randomUUID();
    String id = job.toString();

    assertThat(controller.orphanedPostings(principal)).hasSize(1);
    controller.assignPosting(principal, id, new OrphanedPostingController.Assignee(assignee));

    assertThat(assigned)
        .singleElement()
        .satisfies(c -> assertThat(c.assignee().value()).isEqualTo(assignee));
    var empty = new OrphanedPostingController.Assignee(null);
    assertThatThrownBy(() -> controller.assignPosting(principal, id, empty))
        .isInstanceOf(ValidationFailedException.class);
  }
}
