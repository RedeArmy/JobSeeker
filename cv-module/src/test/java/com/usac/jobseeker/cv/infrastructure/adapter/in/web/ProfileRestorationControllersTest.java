package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileCommand;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-089 por la API y por la pantalla: el operador sale del token. */
class ProfileRestorationControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID profile = UUID.randomUUID();
  private final List<RestoreReportedProfileCommand> received = new ArrayList<>();
  private boolean restored = true;

  private final ProfileRestorationController api =
      new ProfileRestorationController(
          command -> {
            received.add(command);
            return restored;
          });
  private final ProfileRestorationScreenController screen =
      new ProfileRestorationScreenController(
          command -> {
            received.add(command);
            return restored;
          });

  @Test
  void theApiSendsTheOperatorFromTheTokenAndAnswersNothingWhenItWorked() {
    api.restore(principal, profile.toString());

    assertThat(received)
        .containsExactly(new RestoreReportedProfileCommand(new AccountId(caller), profile));
  }

  @Test
  void theApiSaysNotFoundWhenThereWasNoRemovalAndForAMalformedIdentifier() {
    restored = false;

    var input1 = profile.toString();
    assertThatThrownBy(() -> api.restore(principal, input1)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> api.restore(principal, "no-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  // En la pantalla un doble clic o dos operadores no son un error: siempre vuelve a la cola.
  @Test
  void theScreenGoesBackToTheActionedQueueWhetherOrNotItRestoredAnything() {
    assertThat(screen.restore(principal, profile.toString()))
        .isEqualTo("redirect:/app/operator/reports?status=ACTIONED");
    restored = false;
    assertThat(screen.restore(principal, profile.toString()))
        .isEqualTo("redirect:/app/operator/reports?status=ACTIONED");

    assertThat(received).hasSize(2);
    assertThatThrownBy(() -> screen.restore(principal, "x")).isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("cv/operator-not-found");
  }
}
