package com.usac.jobseeker.ats.application.usecase.requestfollowup;

import java.util.UUID;

/** Puerto de entrada: el reclutador pide información adicional al candidato; devuelve su id. */
public interface RequestFollowUpUseCase {

  UUID execute(RequestFollowUpCommand command);
}
