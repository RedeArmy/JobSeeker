package com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListBrandedCvTemplatesService implements ListBrandedCvTemplatesUseCase {

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort store;
  private final BrandedCvPort cvs;

  public ListBrandedCvTemplatesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort store,
      BrandedCvPort cvs) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.store = Objects.requireNonNull(store, "store");
    this.cvs = Objects.requireNonNull(cvs, "cvs");
  }

  @Override
  @Transactional(readOnly = true)
  public List<BrandedCvPort.Template> execute(AccountId recruiter, UUID applicationId) {
    if (!capabilities.isRecruiter(recruiter)) {
      throw new ForbiddenCapabilityException();
    }
    store
        .findById(new ApplicationId(applicationId))
        .filter(a -> !a.candidateAccountId().equals(recruiter))
        .filter(a -> jobs.jobStatus(recruiter, a.jobPostingId()).isPresent())
        .orElseThrow(NotFoundException::new);
    return cvs.templatesOf(recruiter);
  }
}
