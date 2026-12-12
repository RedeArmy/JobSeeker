package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Por qué una cuenta está verificada. Se valida en el constructor las combinaciones que la base
 * también repite: un independiente solo lo concede un operador y no es de una empresa, y un aval
 * siempre dice quién avaló.
 *
 * @param companyId la empresa, para las vías de empresa que la usan; nulo en la de operador
 * @param decidedBy el operador, si lo hubo
 * @param endorsedBy quien avaló, solo en `ENDORSEMENT`
 * @param needsReview si quien avaló perdió la verificación y un operador debe decidir (D78)
 */
public record VerificationBasis(
    AccountId account,
    VerificationKind kind,
    VerificationMethod method,
    UUID companyId,
    AccountId decidedBy,
    AccountId endorsedBy,
    boolean needsReview,
    Instant verifiedAt) {

  public VerificationBasis {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(verifiedAt, "verifiedAt");
    if ((kind == VerificationKind.INDEPENDENT)
        != (method == VerificationMethod.INDEPENDENT_OPERATOR)) {
      throw new IllegalArgumentException("un independiente lo concede solo un operador");
    }
    if (kind == VerificationKind.INDEPENDENT && companyId != null) {
      throw new IllegalArgumentException("un independiente no es de una empresa");
    }
    if ((method == VerificationMethod.ENDORSEMENT) != (endorsedBy != null)) {
      throw new IllegalArgumentException("un aval dice quién avaló, y solo un aval");
    }
  }

  /** La verificación de empresa que un operador concede, que es la de siempre. */
  public static VerificationBasis byOperator(AccountId account, AccountId operator, Instant now) {
    return new VerificationBasis(
        account,
        VerificationKind.COMPANY,
        VerificationMethod.OPERATOR,
        null,
        operator,
        null,
        false,
        now);
  }

  /**
   * Si dos bases tienen la misma causa; la fecha no cuenta, porque solo dice cuándo se escribió.
   */
  public boolean sameCause(VerificationBasis other) {
    return other != null
        && account.equals(other.account)
        && kind == other.kind
        && method == other.method
        && Objects.equals(companyId, other.companyId)
        && Objects.equals(decidedBy, other.decidedBy)
        && Objects.equals(endorsedBy, other.endorsedBy)
        && needsReview == other.needsReview;
  }

  /** Quien puede avalar a otros: verificado por correo o por un operador, nunca por un aval. */
  public boolean canEndorse() {
    return kind == VerificationKind.COMPANY && method != VerificationMethod.ENDORSEMENT;
  }
}
