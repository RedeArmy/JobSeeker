package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesCommand;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubstageScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID job = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private RuntimeException failure;

  private final SubstageScreenController controller =
      new SubstageScreenController(
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return List.of();
          });

  @Test
  void addingAndRemovingSendTheCallerFromTheTokenAndGoBackToTheBoard() {
    UUID substage = UUID.randomUUID();

    String added = controller.add(principal, job.toString(), " offer ", "Nuevo");
    String removed = controller.remove(principal, job.toString(), substage.toString());

    var who = new AccountId(caller);
    assertThat(added).isEqualTo("redirect:/app/jobs/" + job + "/pipeline");
    assertThat(removed).isEqualTo("redirect:/app/jobs/" + job + "/pipeline");
    assertThat(received)
        .containsExactly(
            new ManageSubstagesCommand.Add(who, job, PipelineStage.OFFER, "Nuevo"),
            new ManageSubstagesCommand.Remove(who, job, substage));
  }

  // Un nombre inválido o repetido no es una página de error: vuelve al tablero con su código.
  @Test
  void aRefusedNameComesBackAsAFixedErrorCode() {
    failure =
        new ValidationFailedException(
            List.of(new com.usac.jobseeker.common.domain.error.FieldViolation("name", "REQUIRED")));
    assertThat(controller.add(principal, job.toString(), "REVIEW", "x"))
        .isEqualTo("redirect:/app/jobs/" + job + "/pipeline?substageError=invalid");

    failure = new AlreadyExistsException();
    assertThat(controller.add(principal, job.toString(), "REVIEW", "x"))
        .isEqualTo("redirect:/app/jobs/" + job + "/pipeline?substageError=duplicate");
  }

  @Test
  void aBadColumnOrIdentifierIsRefusedWithoutReachingTheUseCase() {
    assertThat(controller.add(principal, job.toString(), "FINAL", "x"))
        .endsWith("substageError=invalid");
    assertThat(controller.add(principal, job.toString(), null, "x"))
        .endsWith("substageError=invalid");
    assertThatThrownBy(() -> controller.add(principal, "no-uuid", "NEW", "x"))
        .isInstanceOf(NotFoundException.class);
    assertThat(received).isEmpty();
  }
}
