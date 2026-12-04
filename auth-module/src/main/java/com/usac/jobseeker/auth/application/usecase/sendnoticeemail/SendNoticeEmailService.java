package com.usac.jobseeker.auth.application.usecase.sendnoticeemail;

import com.usac.jobseeker.auth.application.support.AccountContactStorePort;
import com.usac.jobseeker.auth.application.support.NoticeEmailComposer;
import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort;
import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort.NoticeToDeliver;
import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import com.usac.jobseeker.common.application.mail.EmailDeliveryException;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). No es transaccional: el
 * envío puede tardar y no debe retener una conexión (ADR-0016); cada paso sobre la base es una
 * sentencia propia y el estado final se guarda después de enviar.
 *
 * <p>Si el proceso cae entre enviar y guardar `SENT`, el reintento repite el correo: es el precio
 * de la entrega al menos una vez, preferible a perder un aviso.
 */
public class SendNoticeEmailService implements SendNoticeEmailUseCase {

  private static final String USE_CASE = "send_notice_email";
  private static final String NOT_CONFIGURED = "NOT_CONFIGURED";
  private static final String NO_CONTACT = "NO_CONTACT";
  private static final String UNVERIFIED = "UNVERIFIED";
  private static final String OPTED_OUT = "OPTED_OUT";

  private final NotificationDeliveryStorePort deliveries;
  private final AccountContactStorePort contacts;
  private final NotificationPreferencesStorePort preferences;
  private final EmailSenderPort sender;
  private final NoticeEmailComposer composer;
  private final UseCaseMetricsPort metrics;
  private final Settings settings;

  /** Lo configurable de este caso de uso. */
  public record Settings(Clock clock, boolean requireVerifiedEmail) {

    public Settings {
      Objects.requireNonNull(clock, "clock");
    }
  }

  public SendNoticeEmailService(
      NotificationDeliveryStorePort deliveries,
      AccountContactStorePort contacts,
      NotificationPreferencesStorePort preferences,
      EmailSenderPort sender,
      NoticeEmailComposer composer,
      UseCaseMetricsPort metrics,
      Settings settings) {
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.contacts = Objects.requireNonNull(contacts, "contacts");
    this.preferences = Objects.requireNonNull(preferences, "preferences");
    this.sender = Objects.requireNonNull(sender, "sender");
    this.composer = Objects.requireNonNull(composer, "composer");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  @Override
  public SendNoticeEmailResult execute(SendNoticeEmailCommand command) {
    Optional<NoticeToDeliver> found = deliveries.findNotice(command.noticeId());
    if (found.isEmpty()) {
      metrics.count(USE_CASE, "notice_gone");
      return SendNoticeEmailResult.NOTICE_GONE;
    }
    NoticeToDeliver notice = found.get();
    if (deliveries.begin(notice.id(), settings.clock().instant()) != DeliveryStatus.PENDING) {
      metrics.count(USE_CASE, "already_done");
      return SendNoticeEmailResult.ALREADY_DONE;
    }
    Optional<AccountContactStorePort.Contact> contact = contacts.find(notice.account());
    Optional<String> skip = reasonToSkip(notice, contact);
    if (skip.isPresent()) {
      deliveries.finish(
          notice.id(), DeliveryStatus.SKIPPED, skip.get(), settings.clock().instant());
      metrics.count(USE_CASE, "skipped_" + skip.get().toLowerCase(java.util.Locale.ROOT));
      return SendNoticeEmailResult.SKIPPED;
    }
    return deliver(notice, contact.orElseThrow());
  }

  // Cada motivo es final: reintentar no cambia que no haya proveedor, dirección o permiso. Sin
  // dirección verificada no se escribe a nadie: registrarse con el correo ajeno no puede ser una
  // forma de enviarle mensajes (ADR-0022, decisión 3).
  private Optional<String> reasonToSkip(
      NoticeToDeliver notice, Optional<AccountContactStorePort.Contact> contact) {
    if (!sender.isAvailable() || !composer.ready()) {
      return Optional.of(NOT_CONFIGURED);
    }
    if (contact.isEmpty()) {
      return Optional.of(NO_CONTACT);
    }
    if (settings.requireVerifiedEmail() && !contact.get().verified()) {
      return Optional.of(UNVERIFIED);
    }
    if (!notice.type().mandatory()
        && !preferences.isEnabled(notice.account(), notice.type().category())) {
      return Optional.of(OPTED_OUT);
    }
    return Optional.empty();
  }

  private SendNoticeEmailResult deliver(
      NoticeToDeliver notice, AccountContactStorePort.Contact contact) {
    try {
      sender.send(composer.compose(contact.email().value(), notice.account(), notice.type()));
    } catch (EmailDeliveryException e) {
      deliveries.recordFailedAttempt(notice.id(), settings.clock().instant());
      metrics.count(USE_CASE, "failed");
      throw e;
    }
    deliveries.finish(notice.id(), DeliveryStatus.SENT, null, settings.clock().instant());
    metrics.count(USE_CASE, "sent");
    return SendNoticeEmailResult.SENT;
  }
}
