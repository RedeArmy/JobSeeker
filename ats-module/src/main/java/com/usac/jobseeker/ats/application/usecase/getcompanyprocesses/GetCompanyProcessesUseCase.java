package com.usac.jobseeker.ats.application.usecase.getcompanyprocesses;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;
import java.util.UUID;

/**
 * Los procesos que restringen a un reclutador (ADR-0035 D11, D12): candidatos activos con un colega
 * de la empresa, y quienes ya tuvieron un proceso en una vacante. Con `talent-discovery-identity`
 * apagada para él, ninguno.
 */
public interface GetCompanyProcessesUseCase {

  Set<AccountId> inProcessWithColleagues(AccountId recruiter);

  Set<AccountId> alreadyApplied(AccountId recruiter, UUID jobPostingId);

  Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> candidates);
}
