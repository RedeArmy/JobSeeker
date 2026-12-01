package com.usac.jobseeker.auth.application.usecase.exportmydata;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** La propia cuenta pide sus datos; sale de la sesión o del token, nunca de la ruta. */
public record ExportMyDataQuery(AccountId account) {
  public ExportMyDataQuery {
    Objects.requireNonNull(account, "account");
  }
}
