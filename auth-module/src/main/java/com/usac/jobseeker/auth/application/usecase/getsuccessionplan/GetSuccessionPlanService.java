package com.usac.jobseeker.auth.application.usecase.getsuccessionplan;

import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). No exige que la cuenta esté
 * activa: justamente se pregunta cuando pidió eliminarse o ya se anonimizó.
 */
public class GetSuccessionPlanService implements GetSuccessionPlanUseCase {

  private final CompanyStorePort companies;
  private final BackupEligibility eligibility;

  public GetSuccessionPlanService(CompanyStorePort companies, BackupEligibility eligibility) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
  }

  @Override
  @Transactional(readOnly = true)
  public SuccessionPlan execute(AccountId account) {
    Optional<UUID> company =
        companies
            .liveMembership(account)
            .filter(CompanyMembership::isActive)
            .map(CompanyMembership::companyId);
    Optional<AccountId> backup =
        company.flatMap(
            id ->
                companies
                    .backupOf(account)
                    .filter(b -> b.accepted() && b.companyId().equals(id))
                    .map(RecruiterBackup::backup)
                    .filter(b -> eligibility.eligible(b, id)));
    return new SuccessionPlan(company, backup);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean canReceive(AccountId backup, UUID companyId) {
    return eligibility.eligible(backup, companyId);
  }
}
