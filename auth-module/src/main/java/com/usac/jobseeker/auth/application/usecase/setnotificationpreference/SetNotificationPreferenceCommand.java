package com.usac.jobseeker.auth.application.usecase.setnotificationpreference;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Encender o apagar los correos de una categoría; `category` es el nombre en mayúsculas. */
public record SetNotificationPreferenceCommand(
    AccountId account, String category, boolean enabled) {

  public SetNotificationPreferenceCommand {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(category, "category");
  }
}
