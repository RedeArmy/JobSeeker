package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import java.util.UUID;

/**
 * La solicitud de contacto a un sugerido (REQ-C-07): una invitación a postular que el candidato
 * acepta postulando o ignora (BR-VIS-12 y 13).
 */
public interface RequestCandidateContactUseCase {

  /** El identificador de la invitación creada. */
  UUID execute(RequestCandidateContactCommand command);
}
