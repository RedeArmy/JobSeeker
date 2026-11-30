package com.usac.jobseeker.app.infrastructure.security.admin;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.net.URI;
import java.net.http.HttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Borra una identidad en Clavaris con la Secret Key de la organización (ADR-0013, BR-DATA-06). Pide
 * un token nuevo en cada llamada (`client_credentials`, vida de 300 s): el borrado es raro y así no
 * se guarda ningún token entre pasadas. Con tiempos de espera obligatorios, como toda llamada a
 * Clavaris (ADR-0020, regla 12).
 *
 * <p>Solo clasifica; decidir qué hacer con un 403 es del caso de uso (D4 de
 * tdd/account-lifecycle.md). El secreto y el token nunca van al log.
 */
public final class ClavarisIdentityEraser implements IdentityErasurePort {

  private static final Logger LOG = LoggerFactory.getLogger(ClavarisIdentityEraser.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String SCOPE = "platform:accounts:delete";

  private final ClavarisAdminProperties properties;
  private final RestClient http;

  public ClavarisIdentityEraser(ClavarisAdminProperties properties) {
    this.properties = properties;
    JdkClientHttpRequestFactory factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
    factory.setReadTimeout(properties.readTimeout());
    this.http = RestClient.builder().requestFactory(factory).build();
  }

  @Override
  public Outcome erase(AccountId account) {
    if (!properties.configured()) {
      LOG.error(
          "event=identity_erasure_not_configured Falta la Secret Key de borrado de Clavaris"
              + " (CLAVARIS_ADMIN_BASE_URL, CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_*)");
      return Outcome.UNAVAILABLE;
    }
    try {
      String token = token();
      http.post()
          .uri(endpoint("/api/v1/admin/accounts/" + account.value() + ":delete"))
          .headers(h -> h.setBearerAuth(token))
          .retrieve()
          .toBodilessEntity();
      return Outcome.ERASED;
    } catch (HttpStatusCodeException refused) {
      return classify(refused.getStatusCode());
    } catch (ResourceAccessException _) {
      LOG.warn("event=identity_erasure_unreachable Clavaris no respondió a tiempo");
      return Outcome.UNAVAILABLE;
    } catch (TokenUnavailableException _) {
      return Outcome.UNAVAILABLE;
    }
  }

  private Outcome classify(HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.FORBIDDEN)) {
      return Outcome.REFUSED;
    }
    LOG.warn(
        "event=identity_erasure_rejected status={} Clavaris rechazó el borrado", status.value());
    return Outcome.UNAVAILABLE;
  }

  private String token() {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "client_credentials");
    form.add("scope", SCOPE);
    String body;
    try {
      body =
          http.post()
              .uri(endpoint("/oauth2/token"))
              .headers(
                  h ->
                      h.setBasicAuth(
                          properties.accountDeleteKeyId(), properties.accountDeleteKeySecret()))
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .accept(MediaType.APPLICATION_JSON)
              .body(form)
              .retrieve()
              .body(String.class);
    } catch (HttpStatusCodeException rejected) {
      // Un 401 aquí es una Secret Key revocada o mal copiada: hay que corregir la configuración.
      LOG.error(
          "event=identity_erasure_token_rejected status={} Clavaris rechazó la Secret Key",
          rejected.getStatusCode().value());
      throw new TokenUnavailableException();
    }
    try {
      String token = JSON.readTree(body).path("access_token").asString();
      if (token == null || token.isBlank()) {
        throw new TokenUnavailableException();
      }
      return token;
    } catch (JacksonException _) {
      throw new TokenUnavailableException();
    }
  }

  private URI endpoint(String path) {
    String base = properties.baseUrl().toString();
    return URI.create(
        base.endsWith("/") ? base.substring(0, base.length() - 1) + path : base + path);
  }

  /** No se obtuvo un token: es «reintentar luego», nunca un error que se propague. */
  private static final class TokenUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;
  }
}
