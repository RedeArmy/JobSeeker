package com.usac.jobseeker.ats.application.usecase.getcompanyhistory;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/**
 * El historial de la empresa con un candidato al que se llega por un sugerido, un guardado o una
 * postulación propia. Detrás de `talent-discovery-identity`; cada lectura queda auditada.
 */
public interface GetCompanyHistoryUseCase {

  CompanyHistory ofSuggested(AccountId recruiter, UUID jobPostingId, UUID candidateProfileId);

  CompanyHistory ofSaved(AccountId recruiter, UUID savedId);

  CompanyHistory ofApplicant(AccountId recruiter, UUID applicationId);
}
