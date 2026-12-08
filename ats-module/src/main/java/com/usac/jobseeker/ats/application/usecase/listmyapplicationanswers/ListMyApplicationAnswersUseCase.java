package com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * Lo que el candidato respondió al postular, para el detalle de su postulación en `tracker` (TDD de
 * ats y tracker §10.6).
 */
public interface ListMyApplicationAnswersUseCase {

  /**
   * @return en el orden del formulario; vacía si la vacante se postuló con un clic
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si la postulación no existe o
   *     es de otra persona, sin distinguirlo
   */
  List<MyApplicationAnswer> execute(AccountId candidate, UUID applicationId);
}
