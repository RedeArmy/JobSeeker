package com.usac.jobseeker.ats.application.usecase.getstagemessage;

import java.util.Optional;

public interface GetStageMessageUseCase {

  /**
   * Vacío si la postulación no es del candidato, no está en proceso o la columna no tiene mensaje.
   */
  Optional<String> execute(GetStageMessageQuery query);
}
