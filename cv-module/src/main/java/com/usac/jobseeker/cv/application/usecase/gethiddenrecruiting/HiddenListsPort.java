package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Set;

/** Las listas de exclusión propias de `cv`, vistas desde el candidato. */
public interface HiddenListsPort {

  /** Los nombres de empresa que la cuenta excluyó. */
  List<String> excludedCompanyNames(AccountId candidate);

  /** Las cuentas de su lista de exclusión por cuenta (D63). */
  Set<AccountId> excludedAccounts(AccountId candidate);

  /** Los reclutadores que la excluyeron (D18). */
  Set<AccountId> recruitersWhoExcluded(AccountId candidate);
}
