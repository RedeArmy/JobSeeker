package com.usac.jobseeker.matching.application.usecase.recordmatchfeedback;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;

/**
 * Guarda la valoración de un puntaje (BR-MATCH-11): el reclutador, sobre un perfil que se le mostró
 * como sugerido para su vacante; el candidato, sobre su propio puntaje si ya lo vio. Una por par y
 * lado: la última gana.
 */
public interface RecordMatchFeedbackUseCase {

  /**
   * @throws ValidationFailedException si el veredicto o el motivo no son de la lista, o falta el
   *     motivo de una valoración negativa
   * @throws NotFoundException si no hay un puntaje que esa cuenta haya visto para ese par
   */
  void execute(RecordMatchFeedbackCommand command);
}
