package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/**
 * Puerto de salida: la invitación la guarda `job`, dueño de las reglas que salta (BR-ELIG-10), y es
 * `job` quien comprueba que la vacante es del reclutador y está publicada (BR-ELIG-11).
 */
public interface DirectInvitationPort {

  GrantedInvitation invite(
      AccountId owner, UUID jobPostingId, AccountId candidate, UUID candidateProfileId);
}
