package com.usac.jobseeker.app.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.mail.EmailDeliveryException;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/**
 * El adaptador SMTP contra un Mailpit real (ADR-0022): el mismo servidor que usa el desarrollo
 * local. Comprueba lo que llega de verdad: destinatario, asunto con tildes, cuerpo y las cabeceras
 * de baja; y que un proveedor caído se traduce a un error sin la dirección.
 */
class SmtpEmailSenderTest {

  private static final GenericContainer<?> MAILPIT =
      new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.34.0"))
          .withExposedPorts(1025, 8025)
          .waitingFor(Wait.forHttp("/readyz").forPort(8025));

  @BeforeAll
  static void start() {
    MAILPIT.start();
  }

  @AfterAll
  static void stop() {
    MAILPIT.stop();
  }

  private static JavaMailSenderImpl sender(String host, int port) {
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(host);
    sender.setPort(port);
    sender.setDefaultEncoding("UTF-8");
    Properties smtp = sender.getJavaMailProperties();
    smtp.put("mail.smtp.connectiontimeout", "2000");
    smtp.put("mail.smtp.timeout", "2000");
    smtp.put("mail.smtp.writetimeout", "2000");
    return sender;
  }

  private static SmtpEmailSender smtp(int maxPerMinute, Clock clock) {
    return new SmtpEmailSender(
        sender(MAILPIT.getHost(), MAILPIT.getMappedPort(1025)),
        "no-reply@jobseeker.test",
        maxPerMinute,
        clock);
  }

  // El primer mensaje del listado de Mailpit; se lee el JSON, no se busca con una expresión
  // regular.
  private static String firstMessageId(String listing) {
    return JsonMapper.builder()
        .build()
        .readTree(listing)
        .path("messages")
        .path(0)
        .path("ID")
        .asString();
  }

  private static String received(String path) throws Exception {
    return HttpClient.newHttpClient()
        .send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path))
                .build(),
            HttpResponse.BodyHandlers.ofString())
        .body();
  }

  @Test
  void aMessageArrivesWithItsRecipientSubjectBodyAndUnsubscribeHeaders() throws Exception {
    String to = "ana-" + System.nanoTime() + "@example.test";
    smtp(0, Clock.systemUTC())
        .send(
            new EmailMessage(
                to,
                "JobSeeker: tienes una invitación",
                "Revísala en «Invitaciones».",
                Map.of(
                    "List-Unsubscribe", "<https://jobseeker.example/notificaciones/baja?t=x>",
                    "List-Unsubscribe-Post", "List-Unsubscribe=One-Click")));

    String list = received("/api/v1/search?query=" + "to:" + to);
    assertThat(list).contains(to).contains("JobSeeker: tienes una invitación");
    String id = firstMessageId(list);
    assertThat(received("/api/v1/message/" + id)).contains("Revísala en «Invitaciones».");
    assertThat(received("/api/v1/message/" + id + "/headers"))
        .contains("List-Unsubscribe")
        .contains("List-Unsubscribe-Post")
        .contains("no-reply@jobseeker.test");
  }

  @Test
  void anUnreachableProviderBecomesADeliveryErrorWithoutTheAddress() {
    var sender =
        new SmtpEmailSender(
            sender("127.0.0.1", 1), "no-reply@jobseeker.test", 0, Clock.systemUTC());

    var message = new EmailMessage("secreto@example.test", "Asunto", "Cuerpo", Map.of());

    assertThatThrownBy(() -> sender.send(message))
        .isInstanceOf(EmailDeliveryException.class)
        .hasMessageNotContaining("secreto")
        .hasCauseInstanceOf(org.springframework.mail.MailException.class);
  }

  @Test
  void theMinuteLimitRaisesTransientlyAndFreesUpAsTheWindowSlides() {
    var now =
        new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-12-01T12:00:00Z"));
    Clock clock =
        new Clock() {
          @Override
          public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
          }

          @Override
          public Clock withZone(java.time.ZoneId zone) {
            return this;
          }

          @Override
          public Instant instant() {
            return now.get();
          }
        };
    var limited = smtp(2, clock);
    EmailMessage message = new EmailMessage("a@example.test", "Asunto", "Cuerpo", Map.of());

    limited.send(message);
    limited.send(message);
    assertThatThrownBy(() -> limited.send(message)).isInstanceOf(EmailDeliveryException.class);

    now.set(now.get().plus(Duration.ofSeconds(61)));
    limited.send(message);
  }

  @Test
  void itReportsItselfAvailable() {
    assertThat(smtp(0, Clock.systemUTC()).isAvailable()).isTrue();
  }
}
