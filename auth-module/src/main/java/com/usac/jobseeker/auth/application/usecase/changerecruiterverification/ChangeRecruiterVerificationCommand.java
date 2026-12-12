package com.usac.jobseeker.auth.application.usecase.changerecruiterverification;

import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.util.Objects;

/**
 * Cambiar la verificación de una cuenta reclutadora. Lo pide quien verifica (un operador o un flujo
 * de verificación), nunca la propia cuenta por sí sola: nadie se verifica a sí mismo.
 *
 * @param basis por qué se verifica, cuando `target` es `VERIFIED`; si falta, es la verificación de
 *     empresa de un operador, que es la de siempre. Se ignora para los demás destinos
 */
public record ChangeRecruiterVerificationCommand(
    AccountId accountId, RecruiterVerification target, VerificationBasis basis) {

  public ChangeRecruiterVerificationCommand {
    Objects.requireNonNull(accountId, "accountId");
    Objects.requireNonNull(target, "target");
    if (basis != null && !basis.account().equals(accountId)) {
      throw new IllegalArgumentException("la base debe ser de la misma cuenta");
    }
  }

  public ChangeRecruiterVerificationCommand(AccountId accountId, RecruiterVerification target) {
    this(accountId, target, null);
  }
}
