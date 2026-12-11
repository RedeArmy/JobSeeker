package com.usac.jobseeker.cv.application.usecase.managerecruitertemplates;

import java.util.List;

/** Crea, edita y borra las plantillas de marca del reclutador y su logo (BR-CVGEN-01). */
public interface ManageRecruiterTemplatesUseCase {

  /**
   * @return las plantillas del reclutador tras el cambio
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     reclutador
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la función está apagada o
   *     la plantilla no es suya
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException si un dato no vale o
   *     ya hay 10 (`TOO_MANY`)
   * @throws com.usac.jobseeker.common.domain.error.StaleStateException si la versión no es la
   *     vigente
   * @throws com.usac.jobseeker.common.domain.error.FileRejectedException si el logo no se acepta
   */
  List<RecruiterTemplateView> execute(ManageRecruiterTemplatesCommand command);
}
