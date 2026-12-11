package com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Vacía las notas internas sobre las postulaciones de un candidato anonimizado (BR-DATA-05). */
public interface EraseApplicationNotesUseCase {

  void execute(AccountId candidate);
}
