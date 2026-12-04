package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Las preferencias de correo por la API, con la cadena real y tokens firmados (ADR-0022). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InfrastructureTestConfiguration.class)
class NotificationPreferencesApiIntegrationTest {

  private static final String URL = "/api/v1/me/notification-preferences";
  private static final StubIssuer ISSUER = startIssuer();
  private static final TestTokens KEYS = TestTokens.withKey("kid-prefs");

  private static StubIssuer startIssuer() {
    try {
      return new StubIssuer();
    } catch (java.io.IOException failure) {
      throw new IllegalStateException(failure);
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.auth.clavaris.issuer-uri", ISSUER::issuerUri);
    registry.add("jobseeker.auth.clavaris.client-id", () -> TestTokens.CLIENT_ID);
    registry.add("jobseeker.auth.clavaris.client-secret", () -> "secreto-de-prueba");
  }

  @AfterAll
  static void stop() {
    ISSUER.close();
  }

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void publishTheKeys() {
    ISSUER.jwks = KEYS.jwks();
    ISSUER.jwksStatus = 200;
  }

  private String bearer(UUID account) {
    return "Bearer "
        + KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
  }

  private UUID account() {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_candidate_enabled) values (?, true)", id);
    return id;
  }

  @Test
  void everyCategoryStartsOnAndTheChangeIsReadBack() throws Exception {
    UUID ana = account();

    mvc.perform(get(URL).header("Authorization", bearer(ana)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3))
        .andExpect(jsonPath("$[?(@.category == 'INVITATIONS')].enabled").value(true));

    mvc.perform(
            put(URL + "/INVITATIONS")
                .header("Authorization", bearer(ana))
                .contentType("application/json")
                .content("{\"enabled\":false}"))
        .andExpect(status().isNoContent());

    mvc.perform(get(URL).header("Authorization", bearer(ana)))
        .andExpect(jsonPath("$[?(@.category == 'INVITATIONS')].enabled").value(false))
        .andExpect(jsonPath("$[?(@.category == 'ACCOUNT')].enabled").value(true));
  }

  @Test
  void anUnknownCategoryIsAValidationErrorAndSavesNothing() throws Exception {
    UUID ana = account();

    mvc.perform(
            put(URL + "/NO_EXISTE")
                .header("Authorization", bearer(ana))
                .contentType("application/json")
                .content("{\"enabled\":false}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));

    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_preferences where account_id = ?",
                Long.class,
                ana))
        .isZero();
  }

  @Test
  void aCallerSeesAndChangesOnlyTheirOwnPreferences() throws Exception {
    UUID ana = account();
    UUID luis = account();
    mvc.perform(
            put(URL + "/ACCOUNT")
                .header("Authorization", bearer(ana))
                .contentType("application/json")
                .content("{\"enabled\":false}"))
        .andExpect(status().isNoContent());

    mvc.perform(get(URL).header("Authorization", bearer(luis)))
        .andExpect(jsonPath("$[?(@.category == 'ACCOUNT')].enabled").value(true));
  }

  @Test
  void withoutATokenItIsRefused() throws Exception {
    mvc.perform(get(URL)).andExpect(status().isUnauthorized());
  }
}
