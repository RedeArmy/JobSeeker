package com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates;

import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/** Las plantillas con que el reclutador puede generar el CV de marca de una postulación. */
public interface ListBrandedCvTemplatesUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     reclutador
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la postulación no es de una
   *     vacante que gestiona, o la función está apagada (no hay plantillas que ofrecer)
   */
  List<BrandedCvPort.Template> execute(AccountId recruiter, UUID applicationId);
}
