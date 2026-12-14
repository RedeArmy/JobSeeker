package com.usac.jobseeker.job.application.usecase.getcompanypostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCompanyPostingsService implements GetCompanyPostingsUseCase {

  private final ColleaguePostingsPort.Companies companies;
  private final CompanyPostingsPort postings;

  public GetCompanyPostingsService(
      ColleaguePostingsPort.Companies companies, CompanyPostingsPort postings) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.postings = Objects.requireNonNull(postings, "postings");
  }

  @Override
  @Transactional(readOnly = true)
  public List<CompanyPosting> execute(AccountId recruiter) {
    return companies
        .of(recruiter)
        .map(c -> postings.of(c.id(), c.members()))
        .orElseGet(() -> postings.of(null, List.of(recruiter)));
  }
}
