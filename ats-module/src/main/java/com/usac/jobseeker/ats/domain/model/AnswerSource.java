package com.usac.jobseeker.ats.domain.model;

/**
 * De dónde salió una respuesta (BR-APPQ-05, 07 y 09). Lo decide el servidor comparando con el
 * prellenado, nunca el cliente: así nadie marca como «del perfil» un dato que escribió.
 */
public enum AnswerSource {
  CANDIDATE_PROVIDED,
  AUTO_FILLED_FROM_PROFILE
}
