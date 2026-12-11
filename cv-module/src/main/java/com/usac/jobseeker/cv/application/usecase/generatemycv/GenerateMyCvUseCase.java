package com.usac.jobseeker.cv.application.usecase.generatemycv;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Genera el CV propio en PDF a partir del perfil, sin guardar nada (BR-CVGEN-05). */
public interface GenerateMyCvUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad de
   *     candidato
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la función está apagada o
   *     aún no hay perfil profesional
   * @throws com.usac.jobseeker.common.domain.error.FileRejectedException si el PDF excede el tamaño
   *     permitido
   */
  GeneratedCv execute(AccountId account);
}
