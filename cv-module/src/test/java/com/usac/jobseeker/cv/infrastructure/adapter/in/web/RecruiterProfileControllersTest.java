package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileView;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileCommand;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

/** La traducción del cuerpo y del formulario a la orden; sin reglas propias. */
class RecruiterProfileControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<SaveRecruiterProfileCommand> received = new ArrayList<>();
  private RuntimeException failure;
  private final RecruiterProfileView stored =
      new RecruiterProfileView("Acme", List.of("Tech", "Finanzas"), 3);

  private final RecruiterProfileController api =
      new RecruiterProfileController(
          account -> stored,
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return stored;
          });
  private final RecruiterProfileScreenController screen =
      new RecruiterProfileScreenController(
          account -> stored,
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return stored;
          });

  @Test
  void theApiReadsAndSavesWithTheAccountFromTheToken() {
    assertThat(api.mine(principal).company()).isEqualTo("Acme");

    var saved =
        api.save(
            principal,
            new RecruiterProfileController.Request("Acme", List.of("Tech", "Finanzas"), 3L));

    assertThat(saved.version()).isEqualTo(3);
    assertThat(received)
        .containsExactly(
            new SaveRecruiterProfileCommand(
                new AccountId(caller), "Acme", List.of("Tech", "Finanzas"), 3));
  }

  @Test
  void theApiRequiresTheVersion() {
    assertThatThrownBy(
            () ->
                api.save(
                    principal, new RecruiterProfileController.Request("Acme", List.of(), null)))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void theScreenShowsTheProfileWithOneAreaPerLine() {
    Model model = new ConcurrentModel();

    assertThat(screen.page(principal, model)).isEqualTo("cv/recruiter-profile");

    assertThat(model.getAttribute("areas")).isEqualTo("Tech\nFinanzas");
    assertThat(model.getAttribute("version")).isEqualTo(3L);
  }

  @Test
  void theScreenSplitsTheAreasByLineAndConfirmsTheSave() {
    Model model = new ConcurrentModel();

    screen.save(principal, "Acme", "Tech\r\nFinanzas\n\nVentas", 3, model);

    assertThat(received.getFirst().specializations())
        .containsExactly("Tech", "Finanzas", "", "Ventas");
    assertThat(model.getAttribute("notice")).isEqualTo("Guardado.");
    assertThat(model.getAttribute("error")).isNull();
  }

  @Test
  void theScreenTranslatesEachRefusalToItsOwnTextWithoutEchoingInput() {
    failure =
        new ValidationFailedException(
            List.of(
                new com.usac.jobseeker.common.domain.error.FieldViolation("company", "TOO_LONG")));
    Model invalid = new ConcurrentModel();
    screen.save(principal, "Acme", null, 0, invalid);
    failure = new StaleStateException();
    Model stale = new ConcurrentModel();
    screen.save(principal, "Acme", "Tech", 0, stale);

    assertThat(invalid.getAttribute("error")).asString().contains("Revisa los datos");
    assertThat(stale.getAttribute("error")).asString().contains("Otra edición");
    assertThat(invalid.getAttribute("notice")).isNull();
  }
}
