package com.usac.jobseeker.ats.application.usecase.managesavedcandidates;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * La lista personal de candidatos de un reclutador (ADR-0035 §8, BR-DISC-10), detrás de
 * `talent-discovery-identity`. Quien queda oculto por una exclusión o por el proceso de un colega
 * deja de listarse, sin aviso ni conteo.
 */
public interface ManageSavedCandidatesUseCase {

  /** Guarda un sugerido que se le mostró; devuelve el identificador del guardado. */
  UUID saveSuggested(AccountId recruiter, UUID jobPostingId, UUID candidateProfileId);

  /** Guarda a quien postuló a una vacante suya. */
  UUID saveApplicant(AccountId recruiter, UUID applicationId);

  List<SavedCandidate> list(AccountId recruiter);

  void remove(AccountId recruiter, UUID savedId);
}
