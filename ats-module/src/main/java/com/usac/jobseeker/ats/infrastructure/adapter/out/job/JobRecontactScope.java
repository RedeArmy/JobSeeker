package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getrecontactscope.GetRecontactScopeUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** El alcance de la invitación, preguntado a `job` (ARCH-04). */
@Component
public class JobRecontactScope implements RecontactScopePort {

  private final GetRecontactScopeUseCase scope;

  public JobRecontactScope(GetRecontactScopeUseCase scope) {
    this.scope = scope;
  }

  @Override
  public List<UUID> formerPostings(AccountId recruiter) {
    return scope.formerPostings(recruiter);
  }

  @Override
  public boolean canInviteTo(AccountId recruiter, UUID jobPostingId) {
    return scope.canInviteTo(recruiter, jobPostingId);
  }

  @Override
  public boolean canContactFor(AccountId recruiter, UUID jobPostingId) {
    return scope.canContactFor(recruiter, jobPostingId);
  }

  @Override
  public List<Posting> invitablePostings(AccountId recruiter) {
    return scope.invitablePostings(recruiter).stream()
        .map(p -> new Posting(p.id(), p.title()))
        .toList();
  }
}
