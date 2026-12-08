package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.listmyinvitations.Invitation;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.MyEligibilityInvitation;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La API y la pantalla de invitaciones solo traducen. */
class InvitationControllersTest {

  private final Principal principal = UUID.randomUUID()::toString;
  private final UUID invitation = UUID.randomUUID();
  private final UUID job = UUID.randomUUID();
  private final UUID application = UUID.randomUUID();
  private final List<RespondInvitationCommand> answers = new ArrayList<>();
  private final List<Invitation> pending =
      List.of(new Invitation(invitation, job, Instant.parse("2026-11-29T10:00:00Z")));

  private Optional<UUID> answer(RespondInvitationCommand command) {
    answers.add(command);
    return command.accept() ? Optional.of(application) : Optional.empty();
  }

  @Test
  void theApiListsAcceptsAndRejects() {
    var api = new InvitationController(candidate -> pending, this::answer);

    assertThat(api.myInvitations(principal))
        .singleElement()
        .satisfies(v -> assertThat(v.jobPostingId()).isEqualTo(job));
    assertThat(api.acceptInvitation(principal, invitation.toString()).applicationId())
        .isEqualTo(application);
    api.rejectInvitation(principal, invitation.toString());
    assertThat(answers).extracting(RespondInvitationCommand::accept).containsExactly(true, false);
    assertThatThrownBy(() -> api.rejectInvitation(principal, "x"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenRedirectsToTheNewApplicationAndExplainsEveryRefusal() {
    var screen =
        new InvitationScreenController(
            candidate -> pending,
            this::answer,
            query ->
                List.of(
                    new MyEligibilityInvitation(
                        job, "Backend", java.time.Instant.parse("2026-12-04T10:00:00Z"), false)));
    var model = new ExtendedModelMap();

    assertThat(screen.show(principal, "missing", model)).isEqualTo("tracker/invitations");
    assertThat((String) model.get("message")).contains("sube tu CV");
    @SuppressWarnings("unchecked")
    var rows = (List<InvitationScreenController.Row>) model.get("invitations");
    assertThat(rows).singleElement().satisfies(r -> assertThat(r.sentOn()).isEqualTo("2026-11-29"));
    // BR-ELIG-09: las invitaciones directas se listan aparte y se postula desde la vacante.
    assertThat(model)
        .containsEntry(
            "directInvitations",
            List.of(new InvitationScreenController.DirectRow(job, "Backend", "2026-12-04", false)));
    assertThat(screen.notEligible()).isEqualTo("redirect:/app/invitations?message=not_eligible");
    var plain = new ExtendedModelMap();
    screen.show(principal, null, plain);
    assertThat(plain.get("message")).isNull();
    assertThat(screen.accept(principal, invitation.toString()))
        .isEqualTo("redirect:/app/applications/" + application);
    assertThat(screen.reject(principal, invitation.toString())).endsWith("declined");
    assertThat(List.of(screen.missing(), screen.closed(), screen.already(), screen.gone()))
        .allMatch(v -> v.startsWith("redirect:/app/invitations?message="));
    assertThat(screen.forbidden()).isEqualTo("tracker/forbidden");
    assertThatThrownBy(() -> screen.reject(principal, "x")).isInstanceOf(NotFoundException.class);
  }
}
