package com.usac.jobseeker.job.application.usecase.listjobinvitations;

import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo el dueño. */
public class ListJobInvitationsService implements ListJobInvitationsUseCase {

  private static final String USE_CASE = "list_job_invitations";

  private final CandidateInvitationStorePort invitations;
  private final JobChange change;

  public ListJobInvitationsService(CandidateInvitationStorePort invitations, JobChange change) {
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.change = Objects.requireNonNull(change, "change");
  }

  @Override
  @Transactional(readOnly = true)
  public List<JobInvitation> execute(ListJobInvitationsQuery query) {
    change.requireRecruiter(USE_CASE, query.owner());
    JobPosting posting = change.requireOwned(USE_CASE, query.owner(), query.jobPostingId());
    change.done(USE_CASE, "found");
    return invitations.findActiveByPosting(posting.id()).stream()
        .map(i -> new JobInvitation(i.candidateProfileId(), i.createdAt()))
        .toList();
  }
}
