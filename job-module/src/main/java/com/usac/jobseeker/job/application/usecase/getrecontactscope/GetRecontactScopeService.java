package com.usac.jobseeker.job.application.usecase.getrecontactscope;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.PostingAccess;
import com.usac.jobseeker.job.application.support.PostingTransferPort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetRecontactScopeService implements GetRecontactScopeUseCase {

  // Las vacantes recientes de un reclutador; de sobra para el desplegable.
  private static final int LIMIT = 100;

  private final JobPostingStorePort postings;
  private final PostingTransferPort transfers;
  private final PostingAccess access;
  private final SuccessionPort succession;

  public GetRecontactScopeService(
      JobPostingStorePort postings,
      PostingTransferPort transfers,
      PostingAccess access,
      SuccessionPort succession) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.transfers = Objects.requireNonNull(transfers, "transfers");
    this.access = Objects.requireNonNull(access, "access");
    this.succession = Objects.requireNonNull(succession, "succession");
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> formerPostings(AccountId recruiter) {
    return transfers.findFormerProcesses(recruiter, succession.plan(recruiter).companyId());
  }

  // «Con la nueva empresa»: la vacante debe ser de la empresa en que está ahora, no una personal.
  @Override
  @Transactional(readOnly = true)
  public boolean canInviteTo(AccountId recruiter, UUID jobPostingId) {
    return invitable(recruiter, jobPostingId);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean canContactFor(AccountId recruiter, UUID jobPostingId) {
    return postings
        .findById(new JobPostingId(jobPostingId))
        .filter(p -> p.status() == JobStatus.PUBLISHED && p.acceptingApplications())
        .filter(p -> access.manages(recruiter, p))
        .isPresent();
  }

  // Sin anotación: la usan los dos métodos públicos, cada uno ya dentro de su transacción. Llamar a
  // uno anotado desde `this` no pasaría por el proxy de Spring.
  private boolean invitable(AccountId recruiter, UUID jobPostingId) {
    var active = succession.plan(recruiter).companyId();
    JobPostingId id = new JobPostingId(jobPostingId);
    return active.isPresent()
        && postings
            .findById(id)
            .filter(p -> p.status() == JobStatus.PUBLISHED && p.acceptingApplications())
            .filter(p -> access.manages(recruiter, p))
            .isPresent()
        && transfers.companyOf(id).equals(active);
  }

  @Override
  @Transactional(readOnly = true)
  public List<InvitablePosting> invitablePostings(AccountId recruiter) {
    var active = succession.plan(recruiter).companyId();
    return postings.findOwned(recruiter, active, 0, LIMIT).stream()
        .filter(p -> invitable(recruiter, p.id().value()))
        .map(p -> new InvitablePosting(p.id().value(), p.details().title()))
        .toList();
  }
}
