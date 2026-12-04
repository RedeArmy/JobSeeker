package com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.time.Instant;
import java.util.Optional;

/** Puerto de salida: lo que `matching` recuerda de lo mostrado y de cada perfil. */
public interface SuggestionLookupPort {

  /** Si ese perfil se le mostró a ese reclutador para esa vacante desde `since`. */
  boolean shownTo(AccountId viewer, JobPostingId job, CandidateProfileId profile, Instant since);

  /** La cuenta del perfil, solo si hoy es descubrible y no está anonimizado. */
  Optional<AccountId> contactableAccount(CandidateProfileId profile);
}
