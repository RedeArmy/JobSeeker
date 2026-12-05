package com.usac.jobseeker.common.domain.error;

import java.util.List;
import java.util.Objects;

/**
 * El candidato incumple una o más reglas de elegibilidad activas de la vacante (BR-ELIG-02 y 03).
 * Lleva qué regla y por qué, como códigos estables, para que la interfaz le diga qué completar o
 * qué no cumple; nunca un dato del perfil ni el umbral (BR-DATA-01).
 */
public final class ApplicationNotEligibleException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Una regla incumplida.
   *
   * @param ruleType el tipo de regla (`COUNTRY_OF_RESIDENCE`, …)
   * @param reason `MISSING_DATA`, `NOT_COMPARABLE` o `NOT_MET`
   */
  public record UnmetRule(String ruleType, String reason) {
    public UnmetRule {
      Objects.requireNonNull(ruleType, "ruleType");
      Objects.requireNonNull(reason, "reason");
    }
  }

  private final transient List<UnmetRule> unmetRules;

  public ApplicationNotEligibleException(List<UnmetRule> unmet) {
    super(describe(unmet));
    this.unmetRules = List.copyOf(unmet);
  }

  // Se valida antes de super(): una excepción sin reglas incumplidas no existe.
  private static String describe(List<UnmetRule> unmet) {
    if (unmet.isEmpty()) {
      throw new IllegalArgumentException("Debe incumplirse al menos una regla");
    }
    return "El candidato no cumple " + unmet.size() + " regla(s) de elegibilidad";
  }

  public List<UnmetRule> unmet() {
    return unmetRules;
  }
}
