package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.getcompanymembers.GetCompanyMembersUseCase;
import com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.CompanyRegistryPort;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Las empresas registradas y sus miembros, por los casos de uso públicos de `auth` (ARCH-04). */
@Component
public class AuthCompanyRegistry implements CompanyRegistryPort {

  private final ResolveCompanyUseCase companies;
  private final GetCompanyMembersUseCase members;

  public AuthCompanyRegistry(ResolveCompanyUseCase companies, GetCompanyMembersUseCase members) {
    this.companies = companies;
    this.members = members;
  }

  @Override
  public Set<UUID> companiesNamed(Collection<String> names) {
    return companies.executeAll(names);
  }

  @Override
  public Set<AccountId> membersOf(Collection<UUID> companyIds) {
    return members.execute(companyIds);
  }
}
