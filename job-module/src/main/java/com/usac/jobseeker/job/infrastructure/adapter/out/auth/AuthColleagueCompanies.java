package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.getrecruitercompany.GetRecruiterCompanyUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** La empresa del reclutador, por el caso de uso público de `auth` (ARCH-04). */
@Component
public class AuthColleagueCompanies implements ColleaguePostingsPort.Companies {

  private final GetRecruiterCompanyUseCase companies;

  public AuthColleagueCompanies(GetRecruiterCompanyUseCase companies) {
    this.companies = companies;
  }

  @Override
  public Optional<ColleaguePostingsPort.Company> of(AccountId recruiter) {
    return companies
        .execute(recruiter)
        .map(c -> new ColleaguePostingsPort.Company(c.companyId(), c.members()));
  }
}
