package com.usac.jobseeker.job.application.usecase.getcolleaguepostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetColleaguePostingsService implements GetColleaguePostingsUseCase {

  private final ColleaguePostingsPort.Companies companies;
  private final ColleaguePostingsPort postings;

  public GetColleaguePostingsService(
      ColleaguePostingsPort.Companies companies, ColleaguePostingsPort postings) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.postings = Objects.requireNonNull(postings, "postings");
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> execute(AccountId recruiter) {
    return companies
        .of(recruiter)
        .map(company -> postings.postingsOfOthers(recruiter, company))
        .orElseGet(List::of);
  }
}
