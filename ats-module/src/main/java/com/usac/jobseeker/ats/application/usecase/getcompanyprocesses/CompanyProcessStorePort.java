package com.usac.jobseeker.ats.application.usecase.getcompanyprocesses;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Lecturas de `applications` para las restricciones de contacto. */
public interface CompanyProcessStorePort {

  Set<AccountId> activeCandidates(Collection<UUID> jobPostingIds);

  /** Cualquier estado: también quien se retiró ya tuvo su proceso en esa vacante. */
  Set<AccountId> candidatesOf(UUID jobPostingId);

  /** De esas cuentas, las que tienen una postulación, en cualquier estado, a esas vacantes. */
  Set<AccountId> candidatesAmong(Collection<UUID> jobPostingIds, Set<AccountId> accounts);
}
