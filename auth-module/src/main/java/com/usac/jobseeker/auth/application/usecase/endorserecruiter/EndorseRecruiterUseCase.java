package com.usac.jobseeker.auth.application.usecase.endorserecruiter;

/** Avalar a un colega de la empresa, o retirar el aval (ADR-0029 enmienda 1). */
public interface EndorseRecruiterUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la bandera está apagada, el
   *     otro no es de la misma empresa, o no hay un aval que retirar (sin distinguir)
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException si quien avala no
   *     puede: no es reclutador verificado por correo o por un operador
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException `SELF`,
   *     `NOT_ENDORSABLE` o `LIMIT_REACHED`
   */
  void execute(EndorseRecruiterCommand command);
}
