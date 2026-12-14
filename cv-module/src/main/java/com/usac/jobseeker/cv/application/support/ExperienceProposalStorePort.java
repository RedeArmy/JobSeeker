package com.usac.jobseeker.cv.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de las propuestas de experiencia. */
public interface ExperienceProposalStorePort {

  /** Nada si esa postulación ya tuvo propuesta, aunque se haya contestado. */
  void insertIfAbsent(ExperienceProposal proposal, Instant now);

  List<ExperienceProposal> pending(AccountId account);

  Optional<ExperienceProposal> findPending(AccountId account, UUID id);

  /** Solo si sigue pendiente; dos respuestas a la vez no pasan las dos. */
  boolean decide(UUID id, boolean accepted, Instant now);

  /** Retira la que aún no se contestó: la contratación se deshizo. */
  void deletePending(UUID applicationId);
}
