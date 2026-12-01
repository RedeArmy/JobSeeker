package com.usac.jobseeker.auth.application.usecase.getnotificationpreferences;

import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetNotificationPreferencesService implements GetNotificationPreferencesUseCase {

  private final NotificationPreferencesStorePort preferences;
  private final UseCaseMetricsPort metrics;

  public GetNotificationPreferencesService(
      NotificationPreferencesStorePort preferences, UseCaseMetricsPort metrics) {
    this.preferences = Objects.requireNonNull(preferences, "preferences");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public List<NotificationPreference> execute(GetNotificationPreferencesQuery query) {
    Map<NotificationCategory, Boolean> chosen = preferences.explicit(query.account());
    metrics.count("get_notification_preferences", "found");
    return Arrays.stream(NotificationCategory.values())
        .map(
            category ->
                new NotificationPreference(category.name(), chosen.getOrDefault(category, true)))
        .toList();
  }
}
