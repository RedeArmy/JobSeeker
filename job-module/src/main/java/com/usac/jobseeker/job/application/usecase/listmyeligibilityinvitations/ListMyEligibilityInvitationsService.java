package com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo las publicadas: una
 * cerrada o archivada ya no admite postular, así que la invitación no sirve de nada.
 */
public class ListMyEligibilityInvitationsService implements ListMyEligibilityInvitationsUseCase {

  private static final String USE_CASE = "list_my_eligibility_invitations";

  private final CandidateInvitationStorePort invitations;
  private final JobPostingStorePort postings;
  private final UseCaseMetricsPort metrics;

  public ListMyEligibilityInvitationsService(
      CandidateInvitationStorePort invitations,
      JobPostingStorePort postings,
      UseCaseMetricsPort metrics) {
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public List<MyEligibilityInvitation> execute(ListMyEligibilityInvitationsQuery query) {
    List<CandidateInvitation> mine = invitations.findActiveByCandidate(query.candidate());
    Map<JobPostingId, JobPosting> byId =
        postings.findAllByIds(mine.stream().map(CandidateInvitation::posting).toList()).stream()
            .collect(Collectors.toMap(JobPosting::id, Function.identity()));
    metrics.count(USE_CASE, "found");
    return mine.stream()
        .filter(i -> byId.containsKey(i.posting()))
        .filter(i -> byId.get(i.posting()).status() == JobStatus.PUBLISHED)
        .map(
            i -> {
              JobPosting p = byId.get(i.posting());
              return new MyEligibilityInvitation(
                  p.id().value(), p.details().title(), i.createdAt(), p.acceptingApplications());
            })
        .toList();
  }
}
