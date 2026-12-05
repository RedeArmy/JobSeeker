package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

/**
 * Puerto de entrada: el reclutador invita a un candidato que se le sugirió a postular a su vacante
 * aunque incumpla reglas de elegibilidad (BR-ELIG-09 a 12).
 */
public interface GrantDirectInvitationUseCase {

  GrantedInvitation execute(GrantDirectInvitationCommand command);
}
