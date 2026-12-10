package com.usac.jobseeker.auth.application.usecase.sendnoticeemail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.NoticeEmailComposer;
import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort;
import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.InMemoryAccountContacts;
import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.application.mail.EmailDeliveryException;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Cuándo un aviso sale por correo y cuándo se omite, con su motivo (ADR-0022, decisión 4). */
class SendNoticeEmailServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final UUID noticeId = UUID.randomUUID();
  private final InMemoryAccountContacts contacts = new InMemoryAccountContacts();
  private final FakeDeliveries deliveries = new FakeDeliveries();
  private final FakePreferences preferences = new FakePreferences();
  private final List<EmailMessage> sent = new ArrayList<>();
  private final List<String> counted = new ArrayList<>();
  private boolean available = true;
  private boolean providerFails;
  private boolean requireVerified = true;
  private String baseUrl = "https://jobseeker.example";

  private final EmailSenderPort sender =
      new EmailSenderPort() {
        @Override
        public boolean isAvailable() {
          return available;
        }

        @Override
        public void send(EmailMessage message) {
          if (providerFails) {
            throw new EmailDeliveryException("proveedor caído");
          }
          sent.add(message);
        }
      };
  private final UnsubscribeTokenPort tokens =
      new UnsubscribeTokenPort() {
        @Override
        public String issue(AccountId who, NotificationCategory category) {
          return "ficha";
        }

        @Override
        public Optional<Subject> verify(String token) {
          return Optional.empty();
        }
      };

  private SendNoticeEmailService service() {
    return new SendNoticeEmailService(
        deliveries,
        contacts,
        preferences,
        sender,
        new NoticeEmailComposer(baseUrl, "/baja", "/preferencias", tokens),
        (useCase, outcome) -> counted.add(outcome),
        new SendNoticeEmailService.Settings(Clock.fixed(NOW, ZoneOffset.UTC), requireVerified));
  }

  private void notice(NoticeType type) {
    deliveries.notices.put(
        noticeId, new NotificationDeliveryStorePort.NoticeToDeliver(noticeId, account, type));
  }

  private void contact(boolean verified) {
    contacts.saveIfNewer(account, new ContactEmail("ana@example.test"), verified, NOW);
  }

  private SendNoticeEmailResult run() {
    return service().execute(new SendNoticeEmailCommand(noticeId));
  }

  @Test
  void aVerifiedAddressWithTheCategoryOnReceivesTheEmailOnce() {
    notice(NoticeType.BACKUP_REQUESTED);
    contact(true);

    assertThat(run()).isEqualTo(SendNoticeEmailResult.SENT);
    assertThat(run()).isEqualTo(SendNoticeEmailResult.ALREADY_DONE);

    assertThat(sent).hasSize(1);
    assertThat(sent.get(0).to()).isEqualTo("ana@example.test");
    assertThat(deliveries.status).isEqualTo(DeliveryStatus.SENT);
    assertThat(counted).containsExactly("sent", "already_done");
  }

  @Test
  void aMissingNoticeIsLeftAloneBecauseTheAccountWasAnonymized() {
    assertThat(run()).isEqualTo(SendNoticeEmailResult.NOTICE_GONE);

    assertThat(sent).isEmpty();
    assertThat(deliveries.status).isNull();
  }

  @Test
  void withoutAProviderOrAPublicUrlItIsSkippedAsNotConfigured() {
    notice(NoticeType.BACKUP_REQUESTED);
    contact(true);
    available = false;

    assertThat(run()).isEqualTo(SendNoticeEmailResult.SKIPPED);
    assertThat(deliveries.reason).isEqualTo("NOT_CONFIGURED");

    deliveries.reset();
    available = true;
    baseUrl = "";
    assertThat(run()).isEqualTo(SendNoticeEmailResult.SKIPPED);
    assertThat(deliveries.reason).isEqualTo("NOT_CONFIGURED");
    assertThat(sent).isEmpty();
  }

  @Test
  void withoutASavedAddressItIsSkippedAsNoContact() {
    notice(NoticeType.BACKUP_REQUESTED);

    assertThat(run()).isEqualTo(SendNoticeEmailResult.SKIPPED);

    assertThat(deliveries.reason).isEqualTo("NO_CONTACT");
  }

  // ADR-0022, decisión 3: registrarse con el correo de otra persona no puede ser una forma de
  // escribirle.
  @Test
  void anUnverifiedAddressIsSkippedUnlessTheSettingIsOffForDevelopment() {
    notice(NoticeType.BACKUP_REQUESTED);
    contact(false);

    assertThat(run()).isEqualTo(SendNoticeEmailResult.SKIPPED);
    assertThat(deliveries.reason).isEqualTo("UNVERIFIED");

    deliveries.reset();
    requireVerified = false;
    assertThat(run()).isEqualTo(SendNoticeEmailResult.SENT);
  }

  @Test
  void aCategoryTheUserTurnedOffIsSkippedButAMandatoryNoticeIsNot() {
    contact(true);
    preferences.explicit.put(NotificationCategory.ACCOUNT, false);

    notice(NoticeType.BACKUP_REQUESTED);
    assertThat(run()).isEqualTo(SendNoticeEmailResult.SKIPPED);
    assertThat(deliveries.reason).isEqualTo("OPTED_OUT");

    deliveries.reset();
    notice(NoticeType.MEMBERSHIP_APPROVED);
    assertThat(run()).isEqualTo(SendNoticeEmailResult.SENT);
  }

  // La bandeja reintenta con retroceso mientras el proveedor falle: el aviso no se da por perdido.
  @Test
  void aProviderFailureCountsTheAttemptAndRaisesSoTheOutboxRetries() {
    notice(NoticeType.BACKUP_REQUESTED);
    contact(true);
    providerFails = true;

    assertThatThrownBy(this::run).isInstanceOf(EmailDeliveryException.class);
    assertThat(deliveries.status).isEqualTo(DeliveryStatus.PENDING);
    assertThat(deliveries.failedAttempts).isOne();

    providerFails = false;
    assertThat(run()).isEqualTo(SendNoticeEmailResult.SENT);
    assertThat(counted).containsExactly("failed", "sent");
  }

  @Test
  void theCollaboratorsAreRequired() {
    assertThatThrownBy(
            () ->
                new SendNoticeEmailService(
                    null,
                    contacts,
                    preferences,
                    sender,
                    new NoticeEmailComposer(baseUrl, "/baja", "/preferencias", tokens),
                    (u, o) -> {},
                    new SendNoticeEmailService.Settings(Clock.systemUTC(), true)))
        .hasMessageContaining("deliveries");
    assertThatThrownBy(() -> new SendNoticeEmailService.Settings(null, true))
        .hasMessageContaining("clock");
    assertThatThrownBy(() -> new SendNoticeEmailCommand(null)).hasMessageContaining("noticeId");
  }

  private static final class FakeDeliveries implements NotificationDeliveryStorePort {
    final Map<UUID, NoticeToDeliver> notices = new HashMap<>();
    DeliveryStatus status;
    String reason;
    int failedAttempts;

    void reset() {
      status = null;
      reason = null;
      failedAttempts = 0;
    }

    @Override
    public Optional<NoticeToDeliver> findNotice(UUID noticeId) {
      return Optional.ofNullable(notices.get(noticeId));
    }

    @Override
    public DeliveryStatus begin(UUID noticeId, Instant now) {
      if (status == null) {
        status = DeliveryStatus.PENDING;
      }
      return status;
    }

    @Override
    public void recordFailedAttempt(UUID noticeId, Instant now) {
      failedAttempts++;
    }

    @Override
    public void finish(UUID noticeId, DeliveryStatus newStatus, String why, Instant now) {
      status = newStatus;
      reason = why;
    }

    @Override
    public int purgeClosedBefore(Instant cutoff, int limit) {
      return 0;
    }
  }

  private static final class FakePreferences implements NotificationPreferencesStorePort {
    final Map<NotificationCategory, Boolean> explicit = new EnumMap<>(NotificationCategory.class);

    @Override
    public boolean isEnabled(AccountId account, NotificationCategory category) {
      return explicit.getOrDefault(category, true);
    }

    @Override
    public Map<NotificationCategory, Boolean> explicit(AccountId account) {
      return explicit;
    }

    @Override
    public void set(
        AccountId account, NotificationCategory category, boolean enabled, Instant now) {
      explicit.put(category, enabled);
    }
  }
}
