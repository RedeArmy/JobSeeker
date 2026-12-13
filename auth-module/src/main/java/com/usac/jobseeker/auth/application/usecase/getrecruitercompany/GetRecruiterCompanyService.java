package com.usac.jobseeker.auth.application.usecase.getrecruitercompany;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetRecruiterCompanyService implements GetRecruiterCompanyUseCase {

  private final CompanyStorePort companies;
  private final CompanyAliasStorePort aliases;

  public GetRecruiterCompanyService(CompanyStorePort companies, CompanyAliasStorePort aliases) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.aliases = Objects.requireNonNull(aliases, "aliases");
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<RecruiterCompany> execute(AccountId recruiter) {
    return companies
        .liveMembership(recruiter)
        .filter(m -> m.status() == CompanyMembership.Status.ACTIVE)
        .map(
            m ->
                new RecruiterCompany(
                    m.companyId(),
                    aliases.aliasesOf(m.companyId()).stream()
                        .map(CompanyAliasStorePort.Alias::key)
                        .collect(Collectors.toSet()),
                    Set.copyOf(companies.activeMembers(m.companyId()))));
  }
}
