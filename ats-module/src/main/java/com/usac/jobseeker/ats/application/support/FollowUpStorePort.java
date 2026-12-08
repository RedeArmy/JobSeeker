package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: las solicitudes de información adicional y sus preguntas (BR-FUP-01 a 05). */
public interface FollowUpStorePort {

  void insert(FollowUpRequest request);

  Optional<FollowUpRequest> findById(UUID id);

  /** Guarda las respuestas solo si seguía pendiente: falso si otra respuesta llegó antes. */
  boolean saveAnswersIfPending(FollowUpRequest answered);

  /** Las de una postulación, de la más antigua a la más nueva. */
  List<FollowUpRequest> findByApplication(ApplicationId application);

  long countPending(ApplicationId application);

  /** BR-DATA-05: vacía las respuestas de todas las postulaciones de una cuenta. */
  int eraseAnswersOf(AccountId candidate);
}
