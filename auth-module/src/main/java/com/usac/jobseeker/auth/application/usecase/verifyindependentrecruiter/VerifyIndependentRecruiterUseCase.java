package com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter;

/** Verifica a un reclutador como *Independiente verificado* (ADR-0029 enmienda 1). */
public interface VerifyIndependentRecruiterUseCase {

  /**
   * @return `true` si cambió; `false` si ya era independiente verificado
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si quien llama no es operador,
   *     la bandera está apagada o la cuenta no es reclutadora
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException
   *     `SELF_REVIEW_FORBIDDEN` o `HAS_COMPANY` (para una empresa se usa la vía de empresa)
   */
  boolean execute(VerifyIndependentRecruiterCommand command);
}
