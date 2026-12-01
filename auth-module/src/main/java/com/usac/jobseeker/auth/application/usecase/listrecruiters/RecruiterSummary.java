package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;

/**
 * Una cuenta reclutadora. Solo identificadores: quién es lo sabe `cv`, que es quien la muestra.
 *
 * @param since desde cuándo la pidió; si no consta, cuándo se creó la cuenta
 */
public record RecruiterSummary(AccountId account, Instant since) {
  public RecruiterSummary {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(since, "since");
  }
}
