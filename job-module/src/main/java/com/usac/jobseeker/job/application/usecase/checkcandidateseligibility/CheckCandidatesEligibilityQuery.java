package com.usac.jobseeker.job.application.usecase.checkcandidateseligibility;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Qué reglas incumple cada uno de varios candidatos, pedido por el dueño de la vacante. */
public record CheckCandidatesEligibilityQuery(
    AccountId owner, UUID jobPostingId, List<AccountId> candidates) {

  /** Lo que cabe en una página de sugeridos; más sería leer perfiles que nadie mira. */
  public static final int MAX_CANDIDATES = 50;

  public CheckCandidatesEligibilityQuery {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    candidates = List.copyOf(candidates);
    if (candidates.size() > MAX_CANDIDATES) {
      throw new IllegalArgumentException("demasiados candidatos en una consulta");
    }
  }
}
