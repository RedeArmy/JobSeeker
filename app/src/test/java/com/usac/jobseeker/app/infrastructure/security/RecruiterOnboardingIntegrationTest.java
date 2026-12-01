package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * BR-ACCT-09 a 11 contra las cadenas reales: una persona entra como candidata, activa su cuenta de
 * reclutador desde el navegador y un operador la verifica. Ningún paso escribe la capacidad en la
 * base a mano.
 */
class RecruiterOnboardingIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String RECRUITER_PAGE = "/app/account/recruiter";
  private static final String QUEUE = "/app/operator/recruiters";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void theOperatorExists() {
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled) values (?, true) on conflict do nothing",
        OPERATOR);
  }

  private String screen(MockHttpServletRequestBuilder request, UUID account, ResultMatcher expected)
      throws Exception {
    String html =
        mvc.perform(request.with(oidcLogin().idToken(t -> t.subject(account.toString()))))
            .andExpect(expected)
            .andReturn()
            .getResponse()
            .getContentAsString();
    // La CSP no admite estilos en línea (ADR-0020).
    assertThat(html).doesNotContainPattern("<[^>]+ style=");
    return html;
  }

  private MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request, UUID account) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  // La cuenta nace en su primer inicio de sesión, solo como candidata.
  private UUID newPerson() {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_candidate_enabled) values (?, true)", id);
    return id;
  }

  private String verificationOf(UUID account) {
    return jdbc.queryForObject(
        "select recruiter_verification from accounts where id = ?", String.class, account);
  }

  // La base la comparten otras pruebas y la cola muestra primero a quien más espera: se envejece la
  // petición para que quede en la primera página.
  private void atTheHeadOfTheQueue(UUID account) {
    jdbc.update(
        "update accounts set recruiter_requested_at = timestamp '2000-01-01' where id = ?",
        account);
  }

  private boolean requestedAtIsKnown(UUID account) {
    return jdbc.queryForObject(
        "select recruiter_requested_at is not null from accounts where id = ?",
        Boolean.class,
        account);
  }

  private void decide(UUID operator, UUID account, String decision, ResultMatcher expected)
      throws Exception {
    screen(
        post(QUEUE + "/" + account + "/verification").with(csrf()).param("decision", decision),
        operator,
        expected);
  }

  @Test
  void aCandidateBecomesARecruiterAndAnOperatorVerifiesTheAccountFromTheBrowser() throws Exception {
    UUID person = newPerson();
    assertThat(screen(get("/app/home"), person, status().isOk()))
        .contains("Activa tu cuenta de reclutador")
        .doesNotContain("/app/jobs/mine", QUEUE);
    screen(get("/app/jobs/new"), person, status().isForbidden());
    assertThat(screen(get(RECRUITER_PAGE), person, status().isOk()))
        .contains("Activar mi cuenta de reclutador", "name=\"_csrf\"");

    screen(post(RECRUITER_PAGE).with(csrf()), person, status().is3xxRedirection());

    assertThat(screen(get(RECRUITER_PAGE), person, status().isOk()))
        .contains("Sin verificar", "Crear una vacante");
    assertThat(screen(get("/app/home"), person, status().isOk()))
        .contains("/app/jobs/mine")
        .doesNotContain("Activa tu cuenta de reclutador");
    assertThat(screen(get("/app/jobs/new"), person, status().isOk())).contains("Nueva vacante");
    assertThat(verificationOf(person)).isEqualTo("UNVERIFIED");
    assertThat(requestedAtIsKnown(person)).isTrue();
    atTheHeadOfTheQueue(person);

    // El operador la ve en la cola y la verifica.
    assertThat(screen(get("/app/home"), OPERATOR, status().isOk())).contains(QUEUE);
    assertThat(screen(get(QUEUE), OPERATOR, status().isOk()))
        .contains(person.toString(), "Sin perfil profesional", "Verificar");
    decide(OPERATOR, person, "VERIFIED", status().is3xxRedirection());

    assertThat(verificationOf(person)).isEqualTo("VERIFIED");
    assertThat(screen(get(QUEUE).param("status", "VERIFIED"), OPERATOR, status().isOk()))
        .contains(person.toString());
    assertThat(screen(get(RECRUITER_PAGE), person, status().isOk())).contains("Verificada");
    assertThat(
            jdbc.queryForList(
                "select action from audit_log where target_id = ? order by action",
                String.class,
                person))
        .containsExactly("RECRUITER_CAPABILITY_ENABLED", "RECRUITER_VERIFICATION_CHANGED");
  }

  @Test
  void onlyAnOperatorSeesTheQueueOrDecides() throws Exception {
    UUID person = newPerson();
    screen(post(RECRUITER_PAGE).with(csrf()), person, status().is3xxRedirection());
    UUID other = newPerson();

    assertThat(screen(get(QUEUE), other, status().isNotFound()))
        .contains("No encontramos esa página");
    decide(other, person, "VERIFIED", status().isNotFound());
    decide(person, person, "VERIFIED", status().isNotFound());
    mvc.perform(api(get("/api/v1/admin/recruiters"), other)).andExpect(status().isNotFound());
    assertThat(verificationOf(person)).isEqualTo("UNVERIFIED");
  }

  @Test
  void theSameFlowWorksThroughTheApiAndAskingTwiceChangesNothing() throws Exception {
    UUID person = newPerson();

    mvc.perform(api(post("/api/v1/me/recruiter-capability"), person))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.changed").value(true))
        .andExpect(jsonPath("$.verification").value("UNVERIFIED"));
    mvc.perform(api(post("/api/v1/me/recruiter-capability"), person))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.changed").value(false));
    atTheHeadOfTheQueue(person);

    mvc.perform(api(get("/api/v1/admin/recruiters").param("size", "50"), OPERATOR))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[?(@.accountId == '" + person + "')]").isNotEmpty());
    mvc.perform(
            api(put("/api/v1/admin/recruiters/" + person + "/verification"), OPERATOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"VERIFIED\"}"))
        .andExpect(status().isOk());
    mvc.perform(api(get("/api/v1/admin/recruiters").param("status", "NADA"), OPERATOR))
        .andExpect(status().isBadRequest());
  }
}
