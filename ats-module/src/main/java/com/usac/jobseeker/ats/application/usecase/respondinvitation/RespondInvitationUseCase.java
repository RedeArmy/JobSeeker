package com.usac.jobseeker.ats.application.usecase.respondinvitation;

import java.util.Optional;
import java.util.UUID;

/** Puerto de entrada: responder; al aceptar devuelve la postulación creada. */
public interface RespondInvitationUseCase {

  Optional<UUID> execute(RespondInvitationCommand command);
}
