package com.usac.jobseeker.ats.application.usecase.submitapplication;

import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * Lo que `job` dice sobre las reglas de elegibilidad de una vacante para un candidato (BR-ELIG-02):
 * `ats` no las evalúa ni las conoce, solo pregunta (`tdd/ats-tracker-modules.md` §4.3).
 */
public interface JobEligibilityPort {

  /**
   * @param hidden una regla incumplida además oculta la vacante: para él no existe (BR-ELIG-04)
   * @param unmet las reglas activas que incumple; vacía si puede postular o fue invitado
   */
  record Eligibility(boolean hidden, List<UnmetRule> unmet) {
    public Eligibility {
      unmet = List.copyOf(unmet);
    }
  }

  Eligibility check(AccountId applicant, UUID jobPostingId);
}
