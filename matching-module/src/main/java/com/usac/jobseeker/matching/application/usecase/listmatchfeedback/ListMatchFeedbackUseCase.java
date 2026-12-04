package com.usac.jobseeker.matching.application.usecase.listmatchfeedback;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/**
 * Las valoraciones para un operador, con los desacuerdos primero (BR-MATCH-11): son los pares que
 * más conviene etiquetar en el protocolo de 300 pares (TD-037).
 */
public interface ListMatchFeedbackUseCase {

  /**
   * @throws NotFoundException si quien pregunta no es operador
   */
  List<FeedbackPair> execute(AccountId operator, int limit);
}
