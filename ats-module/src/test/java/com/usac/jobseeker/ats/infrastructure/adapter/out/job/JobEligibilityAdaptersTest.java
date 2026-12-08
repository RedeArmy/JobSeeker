package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantedInvitation;
import com.usac.jobseeker.ats.application.usecase.submitapplication.JobEligibilityPort;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InvitedCandidate;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La elegibilidad y la invitación directa de `job` llegan a `ats` sin perder nada (ARCH-04). */
class JobEligibilityAdaptersTest {

  private final AccountId applicant = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();

  @Test
  void theVerdictKeepsTheUnmetRulesAndWhetherThePostingIsHidden() {
    var adapter =
        new JobEligibility(
            query -> {
              assertThat(query.candidate()).isEqualTo(applicant);
              assertThat(query.jobPostingId()).isEqualTo(job);
              return new JobEligibilityResult(
                  false,
                  List.of(
                      new JobEligibilityResult.Unmet(0, "COUNTRY_OF_RESIDENCE", "NOT_MET", true)));
            });

    assertThat(adapter.check(applicant, job))
        .isEqualTo(
            new JobEligibilityPort.Eligibility(
                true, List.of(new UnmetRule("COUNTRY_OF_RESIDENCE", "NOT_MET"))));
  }

  @Test
  void theInvitationIsGrantedThroughJob() {
    UUID profile = UUID.randomUUID();
    UUID invitation = UUID.randomUUID();
    AccountId owner = new AccountId(UUID.randomUUID());
    var adapter =
        new JobDirectInvitations(
            command -> {
              assertThat(command)
                  .isEqualTo(new InviteCandidateCommand(owner, job, applicant, profile));
              return new InvitedCandidate(invitation, false);
            });

    assertThat(adapter.invite(owner, job, applicant, profile))
        .isEqualTo(new GrantedInvitation(invitation, false));
  }
}
