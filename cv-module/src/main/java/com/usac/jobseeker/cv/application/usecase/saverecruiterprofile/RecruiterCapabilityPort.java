package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Puerto de salida: ¿la cuenta tiene habilitada la capacidad de reclutador? La capacidad es de
 * `auth`; `cv` solo la pregunta, porque editar o publicar un perfil de reclutador sin ella no
 * tendría sentido (BR-ACCT-04).
 */
public interface RecruiterCapabilityPort {

  boolean isRecruiter(AccountId accountId);
}
