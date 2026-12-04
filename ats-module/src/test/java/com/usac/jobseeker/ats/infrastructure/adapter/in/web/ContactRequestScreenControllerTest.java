package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactCommand;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El botón «Solicitar contacto» vuelve a los sugeridos con el resultado (BR-VIS-12). */
class ContactRequestScreenControllerTest {

  private final UUID recruiter = UUID.randomUUID();
  private final Principal principal = recruiter::toString;
  private final String job = UUID.randomUUID().toString();
  private final String profile = UUID.randomUUID().toString();
  private final List<RequestCandidateContactCommand> sent = new ArrayList<>();
  private RuntimeException failure;

  private final ContactRequestScreenController screen =
      new ContactRequestScreenController(
          command -> {
            if (failure != null) {
              throw failure;
            }
            sent.add(command);
            return UUID.randomUUID();
          });

  private String back(String message) {
    return "redirect:/app/jobs/" + job + "/suggestions?contact=" + message;
  }

  @Test
  void aRequestIsSentForThatPostingAndProfileAndGoesBackToTheSuggestions() {
    assertThat(screen.send(principal, job, profile)).isEqualTo(back("sent"));

    assertThat(sent)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.recruiter().value()).isEqualTo(recruiter);
              assertThat(c.jobPostingId()).hasToString(job);
              assertThat(c.candidateProfileId()).hasToString(profile);
            });
  }

  @Test
  void aRepeatedOrUnavailableRequestIsToldInTheList() {
    failure = new InvalidStateException();
    assertThat(screen.send(principal, job, profile)).isEqualTo(back("already"));
    failure = new NotFoundException();
    assertThat(screen.send(principal, job, profile)).isEqualTo(back("gone"));
  }

  @Test
  void aMalformedPostingIsNotFoundAndHasNoListToGoBackTo() {
    assertThatThrownBy(() -> screen.send(principal, "x", profile))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("ats/not-found");
    assertThat(screen.forbidden()).isEqualTo("ats/forbidden");
  }
}
