package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * La identidad de varios candidatos por su identificador de perfil. Interna: la consume `matching`,
 * solo con perfiles que acaba de sugerir a ese reclutador. No aparece quien no es descubrible, está
 * anonimizado o no tiene encendido `talent-discovery-identity`.
 */
public interface GetCandidateIdentitiesUseCase {

  Map<UUID, CandidateIdentity> execute(Collection<UUID> candidateProfileIds);
}
