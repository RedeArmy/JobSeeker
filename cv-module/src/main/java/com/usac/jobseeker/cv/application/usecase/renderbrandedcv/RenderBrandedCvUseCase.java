package com.usac.jobseeker.cv.application.usecase.renderbrandedcv;

import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;

/**
 * Superficie de `cv` que consume `ats` (BR-CVGEN-02): arma el PDF desde el perfil del candidato sin
 * alterarlo y deja registrada la exportación.
 */
public interface RenderBrandedCvUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     reclutador
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la función está apagada, la
   *     plantilla no es del reclutador, o el candidato no tiene perfil o fue anonimizado
   */
  GeneratedCv execute(RenderBrandedCvCommand command);
}
