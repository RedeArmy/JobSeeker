package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

/** Crea o actualiza lo que el perfil de reclutador añade al profesional (BR-ACCT-07). */
public interface SaveRecruiterProfileUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException si algún dato no vale
   * @throws com.usac.jobseeker.common.domain.error.StaleStateException si la versión no es la
   *     vigente
   */
  RecruiterProfileView execute(SaveRecruiterProfileCommand command);
}
