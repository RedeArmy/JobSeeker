package com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * La cuenta del candidato que el reclutador señala, solo si ese perfil se le mostró como sugerido
 * para esa vacante y sigue descubrible (BR-VIS-12). La cuenta es para el módulo que lo pide, nunca
 * para el reclutador: la tarjeta sigue enmascarada.
 */
public interface ResolveSuggestedCandidateUseCase {

  /**
   * @throws SuggestionsDeniedException si el reclutador no está verificado o está suspendido
   * @throws NotFoundException si no se le mostró, ya no es descubrible o no existe: no se distingue
   */
  AccountId execute(ResolveSuggestedCandidateQuery query);
}
