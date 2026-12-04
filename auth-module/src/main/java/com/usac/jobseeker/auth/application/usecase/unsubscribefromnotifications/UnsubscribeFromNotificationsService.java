package com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications;

import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class UnsubscribeFromNotificationsService implements UnsubscribeFromNotificationsUseCase {

  private static final String USE_CASE = "unsubscribe_from_notifications";

  private final UnsubscribeTokenPort tokens;
  private final NotificationPreferencesStorePort preferences;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public UnsubscribeFromNotificationsService(
      UnsubscribeTokenPort tokens,
      NotificationPreferencesStorePort preferences,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.tokens = Objects.requireNonNull(tokens, "tokens");
    this.preferences = Objects.requireNonNull(preferences, "preferences");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Optional<String> inspect(String token) {
    return tokens.verify(token).map(subject -> subject.category().name());
  }

  @Override
  @Transactional
  public Optional<String> execute(String token) {
    Optional<UnsubscribeTokenPort.Subject> subject = tokens.verify(token);
    if (subject.isEmpty()) {
      metrics.count(USE_CASE, "invalid_token");
      return Optional.empty();
    }
    preferences.set(subject.get().account(), subject.get().category(), false, clock.instant());
    metrics.count(USE_CASE, "unsubscribed");
    return Optional.of(subject.get().category().name());
  }
}
