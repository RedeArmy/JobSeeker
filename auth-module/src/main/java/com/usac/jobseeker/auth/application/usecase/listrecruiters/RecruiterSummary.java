package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.util.Objects;

/**
 * Una cuenta reclutadora. Solo identificadores: quién es lo sabe `cv`, que es quien la muestra.
 *
 * @param since desde cuándo la pidió; si no consta, cuándo se creó la cuenta
 * @param badge la insignia que tiene hoy (`NONE` si no está verificada)
 * @param method la vía con que se verificó; nulo si no lo está
 * @param needsReview si quien la avaló perdió la verificación y un operador debe decidir (D78)
 */
public record RecruiterSummary(
    AccountId account,
    Instant since,
    RecruiterBadge badge,
    VerificationMethod method,
    boolean needsReview) {

  /** Una cuenta sin causa registrada (la de un operador, anterior a las vías nuevas). */
  public RecruiterSummary(AccountId account, Instant since) {
    this(account, since, RecruiterBadge.NONE, null, false);
  }

  public RecruiterSummary {
    Objects.requireNonNull(badge, "badge");
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(since, "since");
  }
}
