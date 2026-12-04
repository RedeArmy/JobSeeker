package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.PastCandidate;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La API y la pantalla de volver a invitar solo traducen. */
class RecontactControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID candidate = UUID.randomUUID();
  private final UUID job = UUID.randomUUID();
  private final List<InviteCandidateCommand> invited = new ArrayList<>();
  private final List<PastCandidate> candidates =
      List.of(new PastCandidate(candidate, "Ana", "Backend"));

  private final RecontactController api =
      new RecontactController(
          recruiter -> candidates,
          command -> {
            invited.add(command);
            return UUID.randomUUID();
          });

  @Test
  void theApiListsAndInvitesRequiringBothIds() {
    assertThat(api.pastCandidates(principal)).containsExactlyElementsOf(candidates);
    assertThat(api.inviteCandidate(principal, new RecontactController.Invite(candidate, job)))
        .isNotNull();
    assertThat(invited)
        .singleElement()
        .satisfies(c -> assertThat(c.candidate()).isEqualTo(new AccountId(candidate)));
    var empty = new RecontactController.Invite(null, null);
    assertThatThrownBy(() -> api.inviteCandidate(principal, empty))
        .isInstanceOfSatisfying(
            ValidationFailedException.class, e -> assertThat(e.violations()).hasSize(2));
  }

  @Test
  void theScreenOffersOnlyInvitablePostingsAndRedirectsWithACode() {
    var screen =
        new RecontactScreenController(
            recruiter -> candidates,
            command -> {
              invited.add(command);
              return UUID.randomUUID();
            },
            new RecontactScopePort() {
              @Override
              public List<UUID> formerPostings(AccountId recruiter) {
                return List.of();
              }

              @Override
              public boolean canInviteTo(AccountId recruiter, UUID id) {
                return id.equals(job);
              }

              @Override
              public boolean canContactFor(AccountId recruiter, UUID id) {
                return id.equals(job);
              }

              @Override
              public List<Posting> invitablePostings(AccountId recruiter) {
                return List.of(new Posting(job, "Nueva"));
              }
            });
    var model = new ExtendedModelMap();

    assertThat(screen.show(principal, "sent", model)).isEqualTo("ats/recontact");
    assertThat((String) model.get("message")).contains("Invitación enviada");
    @SuppressWarnings("unchecked")
    var postings = (List<RecontactScopePort.Posting>) model.get("postings");
    assertThat(postings).extracting(RecontactScopePort.Posting::title).containsExactly("Nueva");
    assertThat(screen.send(principal, candidate.toString(), job.toString()))
        .isEqualTo("redirect:/app/recontact?message=sent");
    assertThat(screen.already()).endsWith("already");
    assertThat(screen.gone()).endsWith("gone");
    assertThat(screen.forbidden()).isEqualTo("ats/forbidden");
    var unknown = new ExtendedModelMap();
    screen.show(principal, null, unknown);
    assertThat(unknown.get("message")).isNull();
    assertThatThrownBy(() -> screen.send(principal, "x", null))
        .isInstanceOf(NotFoundException.class);
  }
}
