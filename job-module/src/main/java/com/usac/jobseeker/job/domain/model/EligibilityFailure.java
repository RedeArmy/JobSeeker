package com.usac.jobseeker.job.domain.model;

/**
 * Una regla que el candidato incumple, y por qué (BR-ELIG-03): el mensaje le dice qué completar o
 * qué no cumple. No dice nada del umbral más allá de lo que la regla ya pide.
 *
 * @param position la posición de la regla en la vacante
 * @param hidesPosting si la regla además oculta la vacante a quien la incumple (BR-ELIG-04)
 */
public record EligibilityFailure(
    int position, EligibilityRuleType type, Reason reason, boolean hidesPosting) {

  /** Por qué se incumple. */
  public enum Reason {
    /** El perfil no declara el dato que la regla necesita (BR-ELIG-08, *fail-closed*). */
    MISSING_DATA,
    /** El dato está en otra moneda o periodo y no se compara (BR-MATCH-10, BR-ELIG-08). */
    NOT_COMPARABLE,
    /** El dato está declarado y no cumple. */
    NOT_MET
  }
}
