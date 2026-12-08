package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.DirectInvitationPort;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantedInvitation;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InviteCandidateUseCase;
import com.usac.jobseeker.job.application.usecase.invitecandidate.InvitedCandidate;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** La invitación directa por el caso de uso de `job` (ARCH-04). */
@Component
public class JobDirectInvitations implements DirectInvitationPort {

  private final InviteCandidateUseCase useCase;

  public JobDirectInvitations(InviteCandidateUseCase invite) {
    this.useCase = invite;
  }

  @Override
  public GrantedInvitation invite(
      AccountId owner, UUID jobPostingId, AccountId candidate, UUID candidateProfileId) {
    InvitedCandidate invited =
        useCase.execute(
            new InviteCandidateCommand(owner, jobPostingId, candidate, candidateProfileId));
    return new GrantedInvitation(invited.invitationId(), invited.created());
  }
}
