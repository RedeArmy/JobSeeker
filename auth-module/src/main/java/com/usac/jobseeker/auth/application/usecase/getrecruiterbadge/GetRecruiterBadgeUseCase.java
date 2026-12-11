package com.usac.jobseeker.auth.application.usecase.getrecruiterbadge;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.Collection;
import java.util.Map;

/**
 * La insignia que se muestra de un reclutador (D43). Es la superficie que usan otros módulos para
 * mostrarla: nunca leen las tablas de verificación (ARCH-04).
 */
public interface GetRecruiterBadgeUseCase {

  /** `NONE` si la cuenta no está verificada, está suspendida o no es reclutadora. */
  RecruiterBadge of(AccountId account);

  /** Varias cuentas con una consulta; toda cuenta pedida tiene una entrada. */
  Map<AccountId, RecruiterBadge> ofAll(Collection<AccountId> accounts);
}
