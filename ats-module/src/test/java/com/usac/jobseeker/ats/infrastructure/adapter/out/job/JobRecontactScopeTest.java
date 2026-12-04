package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.infrastructure.adapter.out.auth.AuthRecontactNotices;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getrecontactscope.GetRecontactScopeUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Los adaptadores de alcance y de avisos solo traducen. */
class JobRecontactScopeTest {

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();

  @Test
  void scopeAndNoticesArePassedThrough() {
    var scope =
        new JobRecontactScope(
            new GetRecontactScopeUseCase() {
              @Override
              public List<UUID> formerPostings(AccountId recruiter) {
                return List.of(job);
              }

              @Override
              public boolean canInviteTo(AccountId recruiter, UUID jobPostingId) {
                return jobPostingId.equals(job);
              }

              @Override
              public boolean canContactFor(AccountId recruiter, UUID jobPostingId) {
                return !jobPostingId.equals(job);
              }

              @Override
              public List<InvitablePosting> invitablePostings(AccountId recruiter) {
                return List.of(new InvitablePosting(job, "Nueva"));
              }
            });
    List<String> sent = new ArrayList<>();

    assertThat(scope.formerPostings(account)).containsExactly(job);
    assertThat(scope.canInviteTo(account, job)).isTrue();
    assertThat(scope.canContactFor(account, job)).isFalse();
    assertThat(scope.canContactFor(account, UUID.randomUUID())).isTrue();
    assertThat(scope.invitablePostings(account))
        .extracting(com.usac.jobseeker.ats.application.support.RecontactScopePort.Posting::title)
        .containsExactly("Nueva");
    new AuthRecontactNotices((who, type) -> sent.add(type)).notify(account, "RECONTACT_INVITATION");
    assertThat(sent).containsExactly("RECONTACT_INVITATION");
  }
}
