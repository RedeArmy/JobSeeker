package com.usac.jobseeker.app.infrastructure.mail;

import com.usac.jobseeker.common.application.mail.EmailDeliveryException;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.resilience.DependencyGuard;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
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
 *
 * <p>TD-085: el envío pasa por un {@link DependencyGuard}. Corre en el trabajador de la bandeja,
 * que es uno solo: con el proveedor caído, cada aviso gastaría su tiempo de espera completo y
 * retrasaría también a los demás consumidores; con el circuito abierto el fallo es inmediato y la
 * bandeja reintenta con retroceso. Una dirección rechazada no cuenta: es un fallo del mensaje, no
 * del proveedor.
 */
public class SmtpEmailSender implements EmailSenderPort {

  private static final Duration WINDOW = Duration.ofMinutes(1);

  private final JavaMailSender mail;
  private final String from;
  private final int maxPerMinute;
  private final Clock clock;
  private final DependencyGuard guard;
  private final Deque<Instant> recent = new ArrayDeque<>();

  public SmtpEmailSender(
      JavaMailSender mail, String from, int maxPerMinute, Clock clock, DependencyGuard guard) {
    this.mail = Objects.requireNonNull(mail, "mail");
    this.from = Objects.requireNonNull(from, "from");
    this.maxPerMinute = maxPerMinute;
    this.clock = Objects.requireNonNull(clock, "clock");
    this.guard = Objects.requireNonNull(guard, "guard");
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
    Exception failure = deliver(message);
    if (failure != null) {
      // Sin `e.getMessage()` en el texto: los proveedores suelen repetir la dirección rechazada.
      throw new EmailDeliveryException(
          "el proveedor de correo no aceptó el mensaje ("
              + failure.getClass().getSimpleName()
              + ")",
          failure);
    }
  }

  // Devuelve el fallo en vez de lanzarlo para que el protector distinga el del proveedor (cuenta)
  // del
  // de una dirección rechazada (no cuenta). Un rechazo del protector sale como entrega fallida.
  private Exception deliver(EmailMessage message) {
    try {
      return guard.call(
          () -> attempt(message), failure -> failure != null && !isRejectedAddress(failure));
    } catch (DependencyGuard.Rejected rejected) {
      throw new EmailDeliveryException(
          "proveedor de correo protegido ("
              + rejected.reason().name().toLowerCase(java.util.Locale.ROOT)
              + ")",
          rejected);
    }
  }

  private Exception attempt(EmailMessage message) {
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
      return null;
    } catch (MessagingException | MailException e) {
      return e;
    }
  }

  private static boolean isRejectedAddress(Exception failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SendFailedException) {
        return true;
      }
    }
    return false;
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
