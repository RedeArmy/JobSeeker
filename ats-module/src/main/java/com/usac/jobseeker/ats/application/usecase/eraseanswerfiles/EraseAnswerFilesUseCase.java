package com.usac.jobseeker.ats.application.usecase.eraseanswerfiles;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Borra los archivos de respuesta de una cuenta anonimizada (BR-DATA-05, ADR-0021 §6). */
public interface EraseAnswerFilesUseCase {

  /** Idempotente: una segunda entrega del evento no encuentra nada que borrar. */
  void execute(AccountId candidate);
}
