package com.usac.jobseeker.cv.application.usecase.listrecruitertemplates;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateView;
import java.util.List;

/** Las plantillas de marca del reclutador, solo las suyas (BR-CVGEN-01 y 03). */
public interface ListRecruiterTemplatesUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     reclutador
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la función está apagada
   */
  List<RecruiterTemplateView> execute(AccountId owner);
}
