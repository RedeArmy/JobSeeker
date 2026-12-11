package com.usac.jobseeker.auth.application.usecase.setnotificationpreference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesQuery;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesService;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.NotificationPreference;
import com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications.UnsubscribeFromNotificationsService;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Leer, cambiar y dar de baja las preferencias de correo (ADR-0022, decisiones 6 y 7). */
class NotificationPreferenceServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

  private final Map<NotificationCategory, Boolean> stored =
      new EnumMap<>(NotificationCategory.class);
  private final List<String> counted = new ArrayList<>();
  private final AccountId account = new AccountId(UUID.randomUUID());
  private final NotificationPreferencesStorePort preferences =
      new NotificationPreferencesStorePort() {
        @Override
        public boolean isEnabled(AccountId who, NotificationCategory category) {
          return stored.getOrDefault(category, true);
        }

        @Override
        public Map<NotificationCategory, Boolean> explicit(AccountId who) {
          return stored;
        }

        @Override
        public void set(AccountId who, NotificationCategory category, boolean enabled, Instant at) {
          stored.put(category, enabled);
        }
      };
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final SetNotificationPreferenceService set =
      new SetNotificationPreferenceService(preferences, (u, o) -> counted.add(o), clock);
  private final GetNotificationPreferencesService get =
      new GetNotificationPreferencesService(preferences, (u, o) -> counted.add(o));

  @Test
  void everyCategoryIsListedOnUntilTheUserChoosesOtherwise() {
    set.execute(new SetNotificationPreferenceCommand(account, "INVITATIONS", false));

    List<NotificationPreference> all = get.execute(new GetNotificationPreferencesQuery(account));

    assertThat(all)
        .containsExactly(
            new NotificationPreference("ACCOUNT", true),
            new NotificationPreference("INVITATIONS", false),
            new NotificationPreference("APPLICATIONS", true),
            new NotificationPreference("JOB_ALERTS", true));
    assertThat(counted).containsExactly("disabled", "found");
  }

  @Test
  void anUnknownCategoryIsAValidationErrorThatNamesTheFieldNotTheValue() {
    var unknown = new SetNotificationPreferenceCommand(account, "secreto", true);

    assertThatThrownBy(() -> set.execute(unknown))
        .isInstanceOf(ValidationFailedException.class)
        .hasMessageContaining("category")
        .hasMessageNotContaining("secreto");
    assertThat(stored).isEmpty();
    assertThat(counted).containsExactly("invalid");
  }

  @Test
  void unsubscribingTurnsTheTokenCategoryOffAndInspectingChangesNothing() {
    UnsubscribeTokenPort tokens =
        new UnsubscribeTokenPort() {
          @Override
          public String issue(AccountId who, NotificationCategory category) {
            return "x";
          }

          @Override
          public Optional<Subject> verify(String token) {
            return "buena".equals(token)
                ? Optional.of(new Subject(account, NotificationCategory.INVITATIONS))
                : Optional.empty();
          }
        };
    var unsubscribe =
        new UnsubscribeFromNotificationsService(
            tokens, preferences, (u, o) -> counted.add(o), clock);

    assertThat(unsubscribe.inspect("buena")).contains("INVITATIONS");
    assertThat(stored).isEmpty();
    assertThat(unsubscribe.execute("buena")).contains("INVITATIONS");
    assertThat(unsubscribe.execute("buena")).contains("INVITATIONS");
    assertThat(unsubscribe.execute("mala")).isEmpty();
    assertThat(unsubscribe.inspect(null)).isEmpty();

    assertThat(stored).containsOnly(Map.entry(NotificationCategory.INVITATIONS, false));
    assertThat(counted).containsExactly("unsubscribed", "unsubscribed", "invalid_token");
  }

  @Test
  void theCollaboratorsAndCommandFieldsAreRequired() {
    assertThatThrownBy(() -> new GetNotificationPreferencesService(null, (u, o) -> {}))
        .hasMessageContaining("preferences");
    assertThatThrownBy(() -> new SetNotificationPreferenceService(preferences, null, clock))
        .hasMessageContaining("metrics");
    assertThatThrownBy(() -> new SetNotificationPreferenceCommand(null, "ACCOUNT", true))
        .hasMessageContaining("account");
    assertThatThrownBy(() -> new GetNotificationPreferencesQuery(null))
        .hasMessageContaining("account");
    assertThatThrownBy(
            () -> new UnsubscribeFromNotificationsService(null, preferences, (u, o) -> {}, clock))
        .hasMessageContaining("tokens");
  }
}
