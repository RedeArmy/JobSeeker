package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;
import java.util.UUID;

/**
 * Los procesos de la empresa (ADR-0035 D11, D12), que conoce `ats`: lo implementa un adaptador
 * suyo, porque `matching` no puede depender de él.
 */
public interface CompanyProcessPort {

  /** Candidatos con una postulación activa que lleva otro reclutador de la empresa. */
  Set<AccountId> inProcessWithColleagues(AccountId recruiter);

  /** Candidatos que ya tuvieron un proceso en esa vacante. */
  Set<AccountId> alreadyApplied(AccountId recruiter, UUID jobPostingId);

  /** De esos candidatos, a quiénes la empresa ya procesó alguna vez (D12). */
  Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> candidates);
}
