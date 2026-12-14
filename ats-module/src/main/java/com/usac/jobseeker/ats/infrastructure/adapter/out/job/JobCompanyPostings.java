package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.GetCompanyPostingsUseCase;
import java.util.List;
import org.springframework.stereotype.Component;

/** Las vacantes de la empresa, por el caso de uso público de `job` (ARCH-04). */
@Component
public class JobCompanyPostings implements CompanyPostingsPort {

  private final GetCompanyPostingsUseCase postings;

  public JobCompanyPostings(GetCompanyPostingsUseCase postings) {
    this.postings = postings;
  }

  @Override
  public List<Posting> of(AccountId recruiter) {
    return postings.execute(recruiter).stream()
        .map(p -> new Posting(p.id(), p.title(), p.owner()))
        .toList();
  }
}
