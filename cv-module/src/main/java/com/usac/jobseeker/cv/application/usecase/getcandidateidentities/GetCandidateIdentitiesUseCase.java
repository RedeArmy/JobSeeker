package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * La identidad de varios candidatos por su identificador de perfil. Interna: la consume `matching`,
 * solo con perfiles que acaba de sugerir a ese reclutador. Quien no es descubrible o está
 * anonimizado no aparece.
 */
public interface GetCandidateIdentitiesUseCase {

  Map<UUID, CandidateIdentity> execute(Collection<UUID> candidateProfileIds);
}
