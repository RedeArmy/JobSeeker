package com.usac.jobseeker.cv.application.usecase.getcontactrestrictions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Las lecturas propias de `cv`, vistas desde el reclutador. */
public interface ContactRestrictionsPort {

  /** Quienes excluyeron una empresa cuyo nombre normalizado está en `nameKeys` (D5). */
  Set<AccountId> whoExcludedCompany(Collection<String> nameKeys);

  /** Los candidatos que este reclutador excluyó (D6). */
  Set<AccountId> excludedByRecruiter(AccountId recruiter);

  /** Quienes tienen a esta cuenta en su lista de exclusión (D63). */
  Set<AccountId> whoExcludedAccount(AccountId recruiter);

  /** Quienes tienen un puesto activo en esa empresa, propia o cliente (D3, D19). */
  Set<AccountId> employedAt(UUID companyId, LocalDate today);
}
