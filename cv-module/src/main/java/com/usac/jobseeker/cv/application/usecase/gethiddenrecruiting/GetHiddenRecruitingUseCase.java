package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Lo que el descubrimiento oculta a un candidato (ADR-0035 D3, D5, D18, D19, D63): las empresas
 * donde trabaja hoy y las que excluyó, con sus miembros, y los reclutadores que excluyó o que lo
 * excluyeron. Con `talent-discovery-identity` apagada no oculta nada.
 */
public interface GetHiddenRecruitingUseCase {

  HiddenRecruiting execute(AccountId candidate);
}
