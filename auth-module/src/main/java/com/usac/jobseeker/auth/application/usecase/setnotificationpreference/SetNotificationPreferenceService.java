package com.usac.jobseeker.auth.application.usecase.setnotificationpreference;

import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class SetNotificationPreferenceService implements SetNotificationPreferenceUseCase {

  private static final String USE_CASE = "set_notification_preference";

  private final NotificationPreferencesStorePort preferences;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public SetNotificationPreferenceService(
      NotificationPreferencesStorePort preferences, UseCaseMetricsPort metrics, Clock clock) {
    this.preferences = Objects.requireNonNull(preferences, "preferences");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(SetNotificationPreferenceCommand command) {
    NotificationCategory category;
    try {
      category = NotificationCategory.valueOf(command.category());
    } catch (IllegalArgumentException _) {
      metrics.count(USE_CASE, "invalid");
      throw new ValidationFailedException(List.of(new FieldViolation("category", "UNKNOWN")));
    }
    preferences.set(command.account(), category, command.enabled(), clock.instant());
    metrics.count(USE_CASE, command.enabled() ? "enabled" : "disabled");
  }
}
