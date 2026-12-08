package com.usac.jobseeker.ats.application.usecase.erasefollowupanswers;

/**
 * Puerto de entrada, interno: al anonimizar un perfil se vacían sus respuestas a solicitudes de
 * información (BR-DATA-05). Lo dispara el evento `profile.anonymized` de `cv`.
 */
public interface EraseFollowUpAnswersUseCase {

  void execute(EraseFollowUpAnswersCommand command);
}
