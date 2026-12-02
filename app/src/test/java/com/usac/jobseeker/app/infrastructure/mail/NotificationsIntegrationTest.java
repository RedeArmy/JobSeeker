package com.usac.jobseeker.app.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import com.usac.jobseeker.app.infrastructure.outbox.OutboxPoller;
import com.usac.jobseeker.app.infrastructure.outbox.WithoutOutboxScheduler;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/**
 * Los avisos por correo de punta a punta (ADR-0022, `tdd/notifications.md`): un aviso se crea, la
 * bandeja lo entrega, el correo llega a un Mailpit real, y la baja de un clic y las preferencias lo
 * detienen. Con la aplicación completa, Postgres y Redis reales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InfrastructureTestConfiguration.class)
// El sondeo se dispara a mano para que cada prueba controle cuándo ocurre.
@WithoutOutboxScheduler
class NotificationsIntegrationTest {

  private static final String BASE_URL = "https://jobseeker.example";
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

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.mail.host", MAILPIT::getHost);
    registry.add("jobseeker.mail.port", () -> MAILPIT.getMappedPort(1025));
    registry.add("jobseeker.mail.from", () -> "no-reply@jobseeker.test");
    registry.add("jobseeker.auth.notifications.base-url", () -> BASE_URL);
    registry.add("jobseeker.auth.notifications.unsubscribe-key", () -> "clave-de-prueba-larga");
    registry.add("jobseeker.auth.notifications.require-verified-email", () -> "true");
  }

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private OutboxPoller poller;
  @Autowired private NotifyAccountUseCase notify;

  private UUID account(String address, boolean verified) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled, is_recruiter_enabled)"
            + " values (?, true, true)",
        id);
    if (address != null) {
      jdbc.update(
          "insert into account_contacts (account_id, email, email_verified, source_occurred_at,"
              + " updated_at) values (?, ?, ?, now(), now())",
          id,
          address,
          verified);
    }
    return id;
  }

  private static String addressOf(String name) {
    return name + "-" + System.nanoTime() + "@example.test";
  }

  private void notice(UUID account, String type) {
    notify.execute(new AccountId(account), type);
    poller.pollOnce();
  }

  private String deliveryOf(UUID account) {
    return jdbc.queryForObject(
        "select d.status || ':' || coalesce(d.reason, '') from notification_deliveries d"
            + " join account_notices n on n.id = d.notice_id where n.account_id = ?"
            + " order by d.created_at desc limit 1",
        String.class,
        account);
  }

  private static String mailpit(String path) throws Exception {
    return HttpClient.newHttpClient()
        .send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path))
                .build(),
            HttpResponse.BodyHandlers.ofString())
        .body();
  }

  // La ficha usa letras, dígitos, punto, guion y guion bajo: se lee hasta el primer otro carácter.
  private static boolean isTokenCharacter(char c) {
    return Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_';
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

  private static String inboxOf(String address) throws Exception {
    return mailpit(
        "/api/v1/search?query=" + URLEncoder.encode("to:" + address, StandardCharsets.UTF_8));
  }

  private static OidcLoginRequestPostProcessor loggedInAs(UUID subject) {
    return oidcLogin().idToken(token -> token.subject(subject.toString()));
  }

  // ---- el correo llega ----

  @Test
  void aNewNoticeReachesTheMailboxWithItsSentenceAndTheOneClickUnsubscribe() throws Exception {
    String address = addressOf("ana");
    UUID ana = account(address, true);

    notice(ana, "BACKUP_REQUESTED");

    assertThat(deliveryOf(ana)).isEqualTo("SENT:");
    String inbox = inboxOf(address);
    assertThat(inbox).contains(address).contains("JobSeeker: un colega te pide ser su respaldo");
    String id = firstMessageId(inbox);
    assertThat(mailpit("/api/v1/message/" + id))
        .contains("Un colega te pide ser su reclutador de respaldo.")
        .contains(BASE_URL + "/app/home");
    assertThat(mailpit("/api/v1/message/" + id + "/headers"))
        .contains("List-Unsubscribe")
        .contains("List-Unsubscribe-Post");
  }

  @Test
  void anUnverifiedAddressOrOneWithoutContactGetsNothing() throws Exception {
    String unverified = addressOf("sinverificar");
    UUID first = account(unverified, false);
    UUID second = account(null, true);

    notice(first, "BACKUP_REQUESTED");
    notice(second, "BACKUP_REQUESTED");

    assertThat(deliveryOf(first)).isEqualTo("SKIPPED:UNVERIFIED");
    assertThat(deliveryOf(second)).isEqualTo("SKIPPED:NO_CONTACT");
    assertThat(inboxOf(unverified)).contains("\"messages_count\":0");
  }

  // ---- la baja de un clic ----

  private String unsubscribeTokenOf(String address) throws Exception {
    String inbox = inboxOf(address);
    String id = firstMessageId(inbox);
    String body = mailpit("/api/v1/message/" + id);
    String marker = "notificaciones/baja?t=";
    int start = body.indexOf(marker) + marker.length();
    int end = start;
    while (end < body.length() && isTokenCharacter(body.charAt(end))) {
      end++;
    }
    return body.substring(start, end);
  }

  @Test
  void theUnsubscribeLinkConfirmsWithoutChangingAnythingAndThePostTurnsTheCategoryOff()
      throws Exception {
    String address = addressOf("baja");
    UUID ana = account(address, true);
    notice(ana, "BACKUP_REQUESTED");
    String token = unsubscribeTokenOf(address);

    // El GET solo muestra la confirmación: un antivirus que abre el enlace no da de baja a nadie.
    mvc.perform(get("/notificaciones/baja").param("t", token))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Confirmar la baja")));
    assertThat(prefsOf(ana)).isZero();

    // Sin sesión y sin token CSRF, como lo hace un cliente de correo (RFC 8058).
    mvc.perform(
            post("/notificaciones/baja?t=" + token)
                .contentType("application/x-www-form-urlencoded")
                .content("List-Unsubscribe=One-Click"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("te diste de baja")));
    assertThat(prefsOf(ana)).isOne();

    notice(ana, "BACKUP_ACCEPTED");
    assertThat(deliveryOf(ana)).isEqualTo("SKIPPED:OPTED_OUT");
  }

  private long prefsOf(UUID account) {
    return jdbc.queryForObject(
        "select count(*) from notification_preferences where account_id = ? and enabled = false",
        Long.class,
        account);
  }

  @Test
  void aMandatoryNoticeIsStillSentAfterUnsubscribing() throws Exception {
    String address = addressOf("obligatorio");
    UUID ana = account(address, true);
    jdbc.update(
        "insert into notification_preferences (account_id, category, enabled, updated_at)"
            + " values (?, 'ACCOUNT', false, now())",
        ana);

    notice(ana, "MEMBERSHIP_APPROVED");

    assertThat(deliveryOf(ana)).isEqualTo("SENT:");
  }

  @Test
  void anInvalidTokenIsRefusedTheSameWayWhateverIsWrongWithIt() throws Exception {
    for (String bad : new String[] {"", "basura", "a.b.c", UUID.randomUUID() + ".ACCOUNT.firma"}) {
      mvc.perform(get("/notificaciones/baja").param("t", bad))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("no es válido")));
      mvc.perform(post("/notificaciones/baja").param("t", bad))
          .andExpect(status().isBadRequest())
          .andExpect(content().string(containsString("no es válido")));
    }
    mvc.perform(get("/notificaciones/baja"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("no es válido")));
  }

  // ---- las preferencias ----

  @Test
  void theScreenSavesWhatIsCheckedAndTurnsTheRestOff() throws Exception {
    UUID ana = account(addressOf("pantalla"), true);

    mvc.perform(get("/app/account/notifications").with(loggedInAs(ana)))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Avisos por correo")));
    mvc.perform(
            post("/app/account/notifications")
                .with(loggedInAs(ana))
                .with(csrf())
                .param("on", "ACCOUNT"))
        .andExpect(status().is3xxRedirection());

    assertThat(
            jdbc.queryForList(
                "select category from notification_preferences where account_id = ?"
                    + " and enabled = false order by category",
                String.class,
                ana))
        .containsExactly("APPLICATIONS", "INVITATIONS");
  }

  @Test
  void theHomePageLinksToThePreferences() throws Exception {
    mvc.perform(get("/app/home").with(loggedInAs(account(addressOf("inicio"), true))))
        .andExpect(content().string(containsString("/app/account/notifications")));
  }
}
