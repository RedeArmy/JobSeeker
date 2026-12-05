package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.CandidateFacts;

/**
 * Puerto de salida hacia `cv`: los datos del perfil que miran las reglas de elegibilidad. `job` no
 * lee las tablas de `cv` (ADR-0027); el adaptador traduce su lectura a {@link CandidateFacts}.
 */
public interface CandidateFactsPort {

  /** Los datos de la cuenta, o {@link CandidateFacts#NONE} si no tiene perfil de candidato. */
  CandidateFacts of(AccountId account);
}
