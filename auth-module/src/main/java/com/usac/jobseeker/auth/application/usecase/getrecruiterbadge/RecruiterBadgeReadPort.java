package com.usac.jobseeker.auth.application.usecase.getrecruiterbadge;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.Collection;
import java.util.Map;

/**
 * Puerto de salida: la insignia de varias cuentas con una consulta. Una cuenta que no existe, no es
 * reclutadora o no puede actuar no aparece en el resultado.
 */
public interface RecruiterBadgeReadPort {

  Map<AccountId, RecruiterBadge> badgesOf(Collection<AccountId> accounts);
}
