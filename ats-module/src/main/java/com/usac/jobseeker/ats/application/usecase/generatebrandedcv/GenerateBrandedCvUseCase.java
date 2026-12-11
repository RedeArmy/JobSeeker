package com.usac.jobseeker.ats.application.usecase.generatebrandedcv;

import com.usac.jobseeker.ats.application.support.BrandedCvPort;

/** Genera el CV de marca de un postulante con una plantilla del reclutador (BR-CVGEN-04). */
public interface GenerateBrandedCvUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     reclutador
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la postulación no es de una
   *     vacante que el reclutador gestiona, es la propia, o la plantilla no es suya
   */
  BrandedCvPort.Rendered execute(GenerateBrandedCvQuery query);
}
