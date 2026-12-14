package com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * La lista personal de cada reclutador (ADR-0035 D6, D18): deja de ver al candidato y el candidato
 * deja de ver las vacantes de ese reclutador, sin enterarse. No es de la empresa: un colega sigue
 * viéndolo. Detrás de la bandera `talent-discovery-identity`.
 */
public interface ManageRecruiterExclusionsUseCase {

  List<RecruiterExclusion> list(AccountId recruiter);

  /** Idempotente; `404` si el perfil no existe. */
  void add(AccountId recruiter, UUID candidateProfileId);

  void remove(AccountId recruiter, UUID candidateProfileId);
}
