package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.checkcandidateseligibility.CheckCandidatesEligibilityService;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateService;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InvitedCandidate;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsService;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsService;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationCommand;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationService;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La invitación directa (BR-ELIG-09 a 13) y el desglose para el reclutador (BR-ELIG-12). */
class InvitationUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final List<String> notices = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final InviteCandidateService invite =
      new InviteCandidateService(
          f.store.eligibility,
          f.change,
          new InviteCandidateService.Effects(
              (account, type) -> notices.add(account.value() + ":" + type), audit::add),
          f.clock(),
          UUID::randomUUID);
  private final RevokeInvitationService revoke =
      new RevokeInvitationService(f.store.eligibility, f.change, audit::add, f.clock());
  private final ListJobInvitationsService list =
      new ListJobInvitationsService(f.store.eligibility, f.change);
  private final ListMyEligibilityInvitationsService mine =
      new ListMyEligibilityInvitationsService(
          f.store.eligibility,
          f.store,
          (useCase, outcome) -> f.metrics.add(useCase + ":" + outcome));
  private final CheckCandidatesEligibilityService check =
      new CheckCandidatesEligibilityService(
          f.store.eligibility, f.store.eligibility, f.store.eligibility, f.change);

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID profile = UUID.randomUUID();

  private InvitedCandidate invite(JobPostingView view) {
    return invite.execute(
        new InviteCandidateCommand(f.owner, view.posting().id().value(), candidate, profile));
  }

  @Test
  void theOwnerInvitesOnceTheCandidateIsNotifiedOnceAndItIsAudited() {
    JobPostingView published = JobStates.published(f);

    InvitedCandidate first = invite(published);
    InvitedCandidate again = invite(published);

    assertThat(first.created()).isTrue();
    assertThat(again.created()).isFalse();
    assertThat(again.invitationId()).isEqualTo(first.invitationId());
    assertThat(notices).containsExactly(candidate.value() + ":ELIGIBILITY_INVITATION");
    assertThat(audit)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.action()).isEqualTo("ELIGIBILITY_INVITATION_GRANTED");
              assertThat(e.targetId()).isEqualTo(candidate.value());
            });
    assertThat(f.store.eligibility.isInvited(published.posting().id(), candidate)).isTrue();
  }

  // BR-ELIG-11: solo el dueño; para cualquier otro la vacante no existe.
  @Test
  void onlyTheOwnerOfAPublishedPostingCanInvite() {
    JobPostingView draft = f.draft();
    JobPostingView published = JobStates.published(f);
    UUID id = published.posting().id().value();

    assertThatThrownBy(() -> invite(draft)).isInstanceOf(InvalidStateException.class);
    assertThatThrownBy(
            () -> invite.execute(new InviteCandidateCommand(f.stranger, id, candidate, profile)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> invite.execute(new InviteCandidateCommand(f.owner, id, f.owner, profile)))
        .isInstanceOf(InvalidStateException.class);
    assertThatThrownBy(
            () -> invite.execute(new InviteCandidateCommand(candidate, id, candidate, profile)))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(notices).isEmpty();
  }

  // BR-ELIG-13: revocar deja de saltar las reglas y no avisa; se puede volver a invitar.
  @Test
  void revokingEndsTheBypassAndAllowsANewInvitation() {
    JobPostingView published = JobStates.published(f);
    invite(published);

    revoke.execute(new RevokeInvitationCommand(f.owner, published.posting().id(), profile));

    assertThat(f.store.eligibility.isInvited(published.posting().id(), candidate)).isFalse();
    assertThat(audit)
        .extracting(AuditEntry::action)
        .containsExactly("ELIGIBILITY_INVITATION_GRANTED", "ELIGIBILITY_INVITATION_REVOKED");
    assertThatThrownBy(
            () ->
                revoke.execute(
                    new RevokeInvitationCommand(f.owner, published.posting().id(), profile)))
        .isInstanceOf(NotFoundException.class);
    assertThat(invite(published).created()).isTrue();
    assertThat(notices).hasSize(2);
  }

  @Test
  void theOwnerListsByOpaqueProfileAndTheCandidateSeesOnlyPublishedOnes() {
    JobPostingView published = JobStates.published(f);
    invite(published);

    assertThat(list.execute(new ListJobInvitationsQuery(f.owner, published.posting().id())))
        .singleElement()
        .satisfies(i -> assertThat(i.candidateProfileId()).isEqualTo(profile));
    assertThat(mine.execute(new ListMyEligibilityInvitationsQuery(candidate)))
        .singleElement()
        .satisfies(
            m -> {
              assertThat(m.jobPostingId()).isEqualTo(published.posting().id().value());
              assertThat(m.acceptingApplications()).isTrue();
            });

    JobStates.transition(f, published, JobStatus.CLOSED);
    assertThat(mine.execute(new ListMyEligibilityInvitationsQuery(candidate))).isEmpty();
    assertThat(f.metrics).contains("list_my_eligibility_invitations:found");
    assertThatThrownBy(
            () -> list.execute(new ListJobInvitationsQuery(f.stranger, published.posting().id())))
        .isInstanceOf(NotFoundException.class);
  }

  // BR-ELIG-12: el desglose por candidato, con las reglas leídas una vez y la invitación al día.
  @Test
  void theOwnerSeesWhichRulesEachCandidateMissesAndWhoIsInvited() {
    JobPostingView published = JobStates.published(f);
    EligibilityRule relocation = EligibilityCases.rules().get(8);
    f.store.eligibility.replace(published.posting().id(), List.of(relocation));
    AccountId fits = new AccountId(UUID.randomUUID());
    f.store.eligibility.facts.put(fits, EligibilityCases.fits());
    invite(published);
    AccountId missing = new AccountId(UUID.randomUUID());

    Map<AccountId, JobEligibilityResult> results =
        check.execute(
            new CheckCandidatesEligibilityQuery(
                f.owner, published.posting().id().value(), List.of(fits, candidate, missing)));

    assertThat(results.get(fits).eligible()).isTrue();
    assertThat(results.get(candidate).invited()).isTrue();
    assertThat(results.get(candidate).eligible()).isTrue();
    assertThat(results.get(missing).unmet())
        .extracting(JobEligibilityResult.Unmet::ruleType)
        .containsExactly("RELOCATION_WILLINGNESS");
    assertThatThrownBy(
            () ->
                check.execute(
                    new CheckCandidatesEligibilityQuery(
                        f.stranger, published.posting().id().value(), List.of(fits))))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void withoutActiveRulesEveryoneIsEligibleAndNoProfileIsRead() {
    JobPostingView published = JobStates.published(f);
    AccountId someone = new AccountId(UUID.randomUUID());

    Map<AccountId, JobEligibilityResult> results =
        check.execute(
            new CheckCandidatesEligibilityQuery(
                f.owner, published.posting().id().value(), List.of(someone)));

    assertThat(results.get(someone).eligible()).isTrue();
  }
}
