package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.getrecruitercompany.GetRecruiterCompanyUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.RecruiterCompanyPort;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** La empresa del reclutador, por el caso de uso público de `auth` (ARCH-04). */
@Component
public class AuthRecruiterCompany implements RecruiterCompanyPort {

  private final GetRecruiterCompanyUseCase companies;

  public AuthRecruiterCompany(GetRecruiterCompanyUseCase companies) {
    this.companies = companies;
  }

  @Override
  public Optional<Company> companyOf(AccountId recruiter) {
    return companies.execute(recruiter).map(c -> new Company(c.companyId(), c.nameKeys()));
  }
}
