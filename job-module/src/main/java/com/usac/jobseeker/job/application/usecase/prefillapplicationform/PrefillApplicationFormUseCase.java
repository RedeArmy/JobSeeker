package com.usac.jobseeker.job.application.usecase.prefillapplicationform;

/**
 * Las preguntas de una vacante con lo que el perfil del candidato ya responde (BR-APPQ-05) y la
 * huella del formulario (BR-APPQ-13). Lo usan `tracker` para pintarlo y `ats` para validar el envío
 * y decidir el origen de cada respuesta (TDD de ats y tracker §10.6).
 */
public interface PrefillApplicationFormUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la vacante no existe, no es
   *     visible para candidatos u oculta para este (BR-JOB-11, BR-ELIG-04)
   */
  ApplicationForm execute(PrefillApplicationFormQuery query);
}
