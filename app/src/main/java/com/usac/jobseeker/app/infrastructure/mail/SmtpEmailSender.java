package com.usac.jobseeker.app.infrastructure.mail;

import com.usac.jobseeker.common.application.mail.EmailDeliveryException;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Envía por SMTP (ADR-0022): Mailpit en desarrollo y Resend en producción, con el mismo adaptador.
 * Un fallo se traduce a {@link EmailDeliveryException} sin la dirección del destinatario, para que
 * ni el mensaje ni un registro la lleven (BR-DATA-01).
 */
public class SmtpEmailSender implements EmailSenderPort {

  private static final Duration WINDOW = Duration.ofMinutes(1);

  private final JavaMailSender mail;
  private final String from;
  private final int maxPerMinute;
  private final Clock clock;
  private final Deque<Instant> recent = new ArrayDeque<>();

  public SmtpEmailSender(JavaMailSender mail, String from, int maxPerMinute, Clock clock) {
    this.mail = Objects.requireNonNull(mail, "mail");
    this.from = Objects.requireNonNull(from, "from");
    this.maxPerMinute = maxPerMinute;
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public boolean isAvailable() {
    return true;
  }

  @Override
  public void send(EmailMessage message) {
    if (!acquire()) {
      // Es transitorio: la bandeja reintenta con retroceso y el aviso sale al caer el ritmo.
      throw new EmailDeliveryException("tope de envíos por minuto alcanzado");
    }
    try {
      MimeMessage mime = mail.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(mime, false, "UTF-8");
      helper.setFrom(from);
      helper.setTo(message.to());
      helper.setSubject(message.subject());
      helper.setText(message.body(), false);
      for (var header : message.headers().entrySet()) {
        mime.addHeader(header.getKey(), header.getValue());
      }
      mail.send(mime);
    } catch (MessagingException | MailException e) {
      // Sin `e.getMessage()` en el texto: los proveedores suelen repetir la dirección rechazada.
      throw new EmailDeliveryException(
          "el proveedor de correo no aceptó el mensaje (" + e.getClass().getSimpleName() + ")", e);
    }
  }

  // Ventana deslizante de un minuto; 0 desactiva el tope.
  private synchronized boolean acquire() {
    if (maxPerMinute <= 0) {
      return true;
    }
    Instant now = clock.instant();
    while (!recent.isEmpty() && recent.peekFirst().isBefore(now.minus(WINDOW))) {
      recent.pollFirst();
    }
    if (recent.size() >= maxPerMinute) {
      return false;
    }
    recent.addLast(now);
    return true;
  }
}
