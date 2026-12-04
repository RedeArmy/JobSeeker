package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Map;

/** Puerto de salida de las preferencias de correo (ADR-0022, decisión 7). */
public interface NotificationPreferencesStorePort {

  /** Sin fila, la categoría está activa. */
  boolean isEnabled(AccountId account, NotificationCategory category);

  /** Solo lo que la persona cambió. */
  Map<NotificationCategory, Boolean> explicit(AccountId account);

  void set(AccountId account, NotificationCategory category, boolean enabled, Instant now);
}
