package com.usac.jobseeker.auth.application.usecase.getnotificationpreferences;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Las preferencias de correo de la cuenta (ADR-0022, decisión 7). */
public record GetNotificationPreferencesQuery(AccountId account) {

  public GetNotificationPreferencesQuery {
    Objects.requireNonNull(account, "account");
  }
}
