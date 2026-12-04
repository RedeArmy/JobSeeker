package com.usac.jobseeker.matching.application.usecase.recordmatchfeedback;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import java.util.List;
import java.util.Optional;

/** Puerto de salida de las valoraciones y de la cuenta-perfil del candidato (BR-MATCH-11). */
public interface MatchFeedbackStorePort {

  /** Guarda o reemplaza la valoración de ese lado para ese par. */
  void save(MatchFeedback feedback);

  /** Las más recientes primero. */
  List<MatchFeedback> latest(int limit);

  /** El perfil de candidato de una cuenta, si `matching` lo conoce y no está anonimizado. */
  Optional<CandidateProfileId> profileOf(AccountId account);
}
