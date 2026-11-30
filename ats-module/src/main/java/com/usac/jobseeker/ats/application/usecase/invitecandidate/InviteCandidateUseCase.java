package com.usac.jobseeker.ats.application.usecase.invitecandidate;

import java.util.UUID;

/** Puerto de entrada: enviar la invitación; devuelve su identificador. */
public interface InviteCandidateUseCase {

  UUID execute(InviteCandidateCommand command);
}
