package com.usac.jobseeker.auth.application.usecase.getcompanymembers;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCompanyMembersService implements GetCompanyMembersUseCase {

  private final CompanyStorePort companies;

  public GetCompanyMembersService(CompanyStorePort companies) {
    this.companies = Objects.requireNonNull(companies, "companies");
  }

  @Override
  @Transactional(readOnly = true)
  public Set<AccountId> execute(Collection<UUID> companyIds) {
    Set<AccountId> members = new HashSet<>();
    companyIds.forEach(id -> members.addAll(companies.activeMembers(id)));
    return members;
  }
}
