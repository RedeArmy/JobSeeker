package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/**
 * Puerto de salida: qué cuenta hay detrás de un sugerido. Lo resuelve `matching`, que sabe qué le
 * mostró a quién; lanza `NotFoundException` o `SuggestionsDeniedException` si no corresponde.
 */
public interface SuggestedCandidatePort {

  AccountId resolve(AccountId recruiter, UUID jobPostingId, UUID candidateProfileId);
}
