package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * La API con la configuración que el MVP deja vacía: un origen CORS permitido y audiencias propias
 * (un cliente móvil). Comprueba que abrir la API es explícito y que no se abre nada más.
 */
class ApiConfiguredIntegrationTest extends ApiChainIntegrationTest {

  // Propias de esta prueba y por eso un contexto aparte (TD-017): con audiencias configuradas el
  // `client_id` ya no vale, y la cadena por defecto lo necesita.
  @DynamicPropertySource
  static void audiences(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.auth.api.allowed-audiences", () -> "app-movil, app-web");
  }

  @Autowired private MockMvc mvc;

  private MockHttpServletRequestBuilder whoAmI(String audience) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now())
            .subject(UUID.randomUUID().toString())
            .audience(audience)
            .build();
    return get("/api/v1/test/ping").header("Authorization", "Bearer " + token);
  }

  // ---- audiencias propias ----

  @Test
  void everyConfiguredAudienceIsAccepted() throws Exception {
    mvc.perform(whoAmI("app-movil")).andExpect(status().isOk());
    mvc.perform(whoAmI("app-web")).andExpect(status().isOk());
  }

  @Test
  void theClientIdOfJobSeekerIsNoLongerAcceptedOnceAudiencesAreConfiguredExplicitly()
      throws Exception {
    mvc.perform(whoAmI(TestTokens.CLIENT_ID)).andExpect(status().isUnauthorized());
  }

  @Test
  void anAudienceThatWasNotConfiguredIsStillRejected() throws Exception {
    mvc.perform(whoAmI("app-escritorio")).andExpect(status().isUnauthorized());
  }

  // ---- CORS abierto solo al origen configurado ----

  @Test
  void theConfiguredOriginPassesThePreflightWithExactlyWhatItAsksFor() throws Exception {
    MvcResult result =
        mvc.perform(
                options("/api/v1/test/ping")
                    .header("Origin", ALLOWED_ORIGIN)
                    .header("Access-Control-Request-Method", "GET")
                    .header("Access-Control-Request-Headers", "authorization"))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin"))
        .isEqualTo(ALLOWED_ORIGIN);
    assertThat(result.getResponse().getHeader("Access-Control-Allow-Credentials")).isNull();
    assertThat(result.getResponse().getHeader("Access-Control-Max-Age")).isEqualTo("600");
  }

  @Test
  void aSimpleRequestFromTheConfiguredOriginGetsItsCorsHeaders() throws Exception {
    MvcResult result =
        mvc.perform(whoAmI("app-movil").header("Origin", ALLOWED_ORIGIN))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin"))
        .isEqualTo(ALLOWED_ORIGIN);
    assertThat(result.getResponse().getHeader("Access-Control-Expose-Headers"))
        .contains("X-Trace-Id");
  }

  @Test
  void anyOtherOriginIsStillRejectedEvenWithAValidToken() throws Exception {
    for (String origin :
        new String[] {
          "https://evil.example",
          "http://app.ejemplo.test",
          "https://app.ejemplo.test.evil.example",
          "https://sub.app.ejemplo.test"
        }) {
      mvc.perform(whoAmI("app-movil").header("Origin", origin)).andExpect(status().isForbidden());
    }
  }

  @Test
  void aPreflightAskingForAMethodOrHeaderThatIsNotAllowedIsRejected() throws Exception {
    mvc.perform(
            options("/api/v1/test/ping")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "TRACE"))
        .andExpect(status().isForbidden());
    mvc.perform(
            options("/api/v1/test/ping")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "x-cabecera-rara"))
        .andExpect(status().isForbidden());
  }
}
