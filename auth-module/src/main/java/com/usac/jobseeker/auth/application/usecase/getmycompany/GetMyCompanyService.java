package com.usac.jobseeker.auth.application.usecase.getmycompany;

import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetMyCompanyService implements GetMyCompanyUseCase {

  private final CompanyStorePort companies;
  private final RecruiterVerificationReadPort recruiters;
  private final BackupEligibility eligibility;

  public GetMyCompanyService(
      CompanyStorePort companies,
      RecruiterVerificationReadPort recruiters,
      BackupEligibility eligibility) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.recruiters = Objects.requireNonNull(recruiters, "recruiters");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
  }

  @Override
  @Transactional(readOnly = true)
  public MyCompany execute(AccountId account) {
    if (recruiters.findOfActiveRecruiter(account).isEmpty()) {
      throw new ForbiddenCapabilityException();
    }
    Optional<CompanyMembership> membership = companies.liveMembership(account);
    // Una cola de una empresa de un piloto es corta: se comprueba cada miembro.
    List<AccountId> colleagues =
        membership
            .filter(CompanyMembership::isActive)
            .map(
                m ->
                    companies.activeMembers(m.companyId()).stream()
                        .filter(other -> !other.equals(account))
                        .filter(other -> eligibility.eligible(other, m.companyId()))
                        .toList())
            .orElse(List.of());
    List<RecruiterBackup> backing = companies.backing(account);
    return new MyCompany(
        membership.map(m -> new MyCompany.Membership(m.companyName(), m.isActive())),
        colleagues,
        companies.backupOf(account).map(b -> new MyCompany.Backup(b.backup(), b.accepted())),
        backing.stream().filter(b -> !b.accepted()).map(RecruiterBackup::owner).toList(),
        backing.stream().filter(RecruiterBackup::accepted).map(RecruiterBackup::owner).toList());
  }
}
