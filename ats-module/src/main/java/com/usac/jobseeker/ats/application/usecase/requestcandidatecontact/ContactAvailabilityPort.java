package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Puerto de salida: si el candidato está «No disponible» tal como lo puede ver ese reclutador
 * (BR-VIS-06): a quien está excluido no se le revela por la cuota.
 */
public interface ContactAvailabilityPort {

  boolean isUnavailable(AccountId candidate, AccountId recruiter);
}
