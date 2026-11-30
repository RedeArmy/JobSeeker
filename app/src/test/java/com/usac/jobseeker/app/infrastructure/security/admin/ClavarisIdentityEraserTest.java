package com.usac.jobseeker.app.infrastructure.security.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort.Outcome;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * El cliente de borrado contra un Clavaris falso (BR-DATA-06): pide un token con la Secret Key y
 * borra la cuenta con él, y clasifica cada respuesta sin decidir qué hacer con ella (D4).
 */
class ClavarisIdentityEraserTest {

  private static final String KEY_ID = "sk_test_borrado";
  private static final String KEY_SECRET = "secreto-de-prueba";

  private HttpServer server;
  private final List<String> seen = new ArrayList<>();
  private int tokenStatus = 200;
  private String tokenBody = "{\"access_token\":\"tok-1\",\"expires_in\":299}";
  private int deleteStatus = 204;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/oauth2/token", this::token);
    server.createContext("/api/v1/admin/accounts/", this::delete);
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private void token(HttpExchange exchange) throws IOException {
    String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    seen.add("token " + exchange.getRequestHeaders().getFirst("Authorization") + " " + form);
    reply(exchange, tokenStatus, tokenBody);
  }

  private void delete(HttpExchange exchange) throws IOException {
    seen.add(
        exchange.getRequestMethod()
            + " "
            + exchange.getRequestURI().getPath()
            + " "
            + exchange.getRequestHeaders().getFirst("Authorization"));
    reply(exchange, deleteStatus, "");
  }

  private static void reply(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
    if (bytes.length > 0) {
      exchange.getResponseBody().write(bytes);
    }
    exchange.close();
  }

  private ClavarisIdentityEraser eraser(String base) {
    return new ClavarisIdentityEraser(
        new ClavarisAdminProperties(
            URI.create(base),
            KEY_ID,
            KEY_SECRET,
            false,
            Duration.ofSeconds(2),
            Duration.ofSeconds(2)));
  }

  private String base() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @Test
  void aFreshTokenFromTheSecretKeyDeletesTheAccount() {
    AccountId account = new AccountId(UUID.randomUUID());

    assertThat(eraser(base() + "/").erase(account)).isEqualTo(Outcome.ERASED);

    String basic =
        "Basic "
            + Base64.getEncoder()
                .encodeToString((KEY_ID + ":" + KEY_SECRET).getBytes(StandardCharsets.UTF_8));
    assertThat(seen)
        .containsExactly(
            "token " + basic + " grant_type=client_credentials&scope=platform%3Aaccounts%3Adelete",
            "POST /api/v1/admin/accounts/" + account + ":delete Bearer tok-1");
  }

  // D4: un 403 se informa tal cual; decidir que no es un éxito es del caso de uso.
  @Test
  void a403IsARefusalAndA5xxIsUnavailable() {
    deleteStatus = 403;
    assertThat(eraser(base()).erase(new AccountId(UUID.randomUUID()))).isEqualTo(Outcome.REFUSED);
    deleteStatus = 503;
    assertThat(eraser(base()).erase(new AccountId(UUID.randomUUID())))
        .isEqualTo(Outcome.UNAVAILABLE);
  }

  @Test
  void aRejectedOrEmptyTokenIsUnavailableAndNothingIsDeleted() {
    tokenStatus = 401;
    tokenBody = "{\"error\":\"invalid_client\"}";
    assertThat(eraser(base()).erase(new AccountId(UUID.randomUUID())))
        .isEqualTo(Outcome.UNAVAILABLE);
    tokenStatus = 200;
    tokenBody = "{\"token_type\":\"Bearer\"}";
    assertThat(eraser(base()).erase(new AccountId(UUID.randomUUID())))
        .isEqualTo(Outcome.UNAVAILABLE);
    tokenBody = "no es json";
    assertThat(eraser(base()).erase(new AccountId(UUID.randomUUID())))
        .isEqualTo(Outcome.UNAVAILABLE);

    assertThat(seen).allMatch(line -> line.startsWith("token"));
  }

  @Test
  void anUnreachableClavarisIsUnavailable() {
    String down = base();
    server.stop(0);

    assertThat(eraser(down).erase(new AccountId(UUID.randomUUID()))).isEqualTo(Outcome.UNAVAILABLE);
  }

  // Sin la Secret Key no se llama a nadie: la cascada queda pendiente y la bandeja reintenta.
  @Test
  void withoutTheSecretKeyNothingIsCalled() {
    var missing =
        new ClavarisIdentityEraser(
            new ClavarisAdminProperties(
                URI.create(""),
                KEY_ID,
                KEY_SECRET,
                false,
                Duration.ofSeconds(1),
                Duration.ofSeconds(1)));
    var noSecret =
        new ClavarisIdentityEraser(
            new ClavarisAdminProperties(
                URI.create(base()),
                KEY_ID,
                " ",
                false,
                Duration.ofSeconds(1),
                Duration.ofSeconds(1)));

    assertThat(missing.erase(new AccountId(UUID.randomUUID()))).isEqualTo(Outcome.UNAVAILABLE);
    assertThat(noSecret.erase(new AccountId(UUID.randomUUID()))).isEqualTo(Outcome.UNAVAILABLE);
    assertThat(
            new ClavarisAdminProperties(null, null, null, false, Duration.ZERO, Duration.ZERO)
                .configured())
        .isFalse();
    assertThat(seen).isEmpty();
  }
}
