package com.usac.jobseeker.cv.application.usecase.getcontactrestrictions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;

/**
 * A quién no puede ver ni escribir un reclutador por decisión o situación del candidato (ADR-0035
 * §2, reglas 2 a 5). Solo devuelve cuentas, sin decir por qué regla. Las exclusiones explícitas
 * valen siempre; la de cuenta (D63) y el empleo actual, con `talent-discovery-identity` encendida
 * para el reclutador.
 */
public interface GetContactRestrictionsUseCase {

  Set<AccountId> execute(AccountId recruiter);
}
