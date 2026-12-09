package com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Puerto de entrada, interno: al anonimizar un perfil se vacían sus respuestas a los formularios de
 * postulación (BR-DATA-05). La pregunta, el origen y la fecha se conservan, como en los follow-ups.
 * Lo dispara el evento `profile.anonymized` de `cv`.
 */
public interface EraseApplicationAnswersUseCase {

  void execute(AccountId candidate);
}
