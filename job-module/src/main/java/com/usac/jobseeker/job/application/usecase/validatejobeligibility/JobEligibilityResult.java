package com.usac.jobseeker.job.application.usecase.validatejobeligibility;

import com.usac.jobseeker.job.domain.model.EligibilityVerdict;
import java.util.List;

/**
 * Lo que sale del caso de uso hacia otros módulos (ADR-0015, ARCH-04): solo tipos simples, para que
 * `ats` no dependa del modelo de dominio de `job`. Los códigos son los nombres estables del
 * catálogo y del motivo; quien los muestra los traduce.
 *
 * @param invited el candidato tiene una invitación directa vigente (BR-ELIG-10)
 * @param unmet las reglas activas incumplidas, en el orden de la vacante
 */
public record JobEligibilityResult(boolean invited, List<Unmet> unmet) {

  public JobEligibilityResult {
    unmet = List.copyOf(unmet);
  }

  /** Una regla incumplida: su posición, su tipo, el motivo y si oculta la vacante. */
  public record Unmet(int position, String ruleType, String reason, boolean hidesPosting) {}

  public boolean eligible() {
    return unmet.isEmpty();
  }

  /** BR-ELIG-04: basta una incumplida que oculte para que la vacante no exista para él. */
  public boolean hidden() {
    return unmet.stream().anyMatch(Unmet::hidesPosting);
  }

  public static JobEligibilityResult of(EligibilityVerdict verdict) {
    return new JobEligibilityResult(
        verdict.invited(),
        verdict.failures().stream()
            .map(f -> new Unmet(f.position(), f.type().name(), f.reason().name(), f.hidesPosting()))
            .toList());
  }
}
