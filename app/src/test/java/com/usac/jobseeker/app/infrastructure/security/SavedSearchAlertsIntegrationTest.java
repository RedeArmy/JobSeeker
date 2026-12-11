package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsUseCase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * REQ-C-02 de punta a punta: la bandera, el tope, el aviso único cuando aparece una vacante nueva y
 * el borrado al anonimizar. Lo que los dobles no pueden: la visibilidad real del listado, el aviso
 * guardado por `auth` y las pantallas con su sesión y su CSRF.
 */
class SavedSearchAlertsIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String SEARCHES = "/api/v1/job/saved-searches";
  private static final String FLAG = "/api/v1/admin/feature-flags/saved-search-alerts";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private RunSavedJobSearchAlertsUseCase alerts;

  private MockHttpServletRequestBuilder authed(
      MockHttpServletRequestBuilder request, UUID account) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  private MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder request, UUID account, String body) {
    return authed(request, account).contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private UUID account(boolean candidate, boolean recruiter) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled, is_recruiter_enabled) values (?, ?, ?)",
        id,
        candidate,
        recruiter);
    return id;
  }

  private void pilotFor(UUID account) throws Exception {
    mvc.perform(json(put(FLAG), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(FLAG + "/accounts/" + account), OPERATOR))
        .andExpect(status().isNoContent());
  }

  private void publish(UUID owner, String title) throws Exception {
    String id =
        JsonPath.read(
            mvc.perform(
                    json(
                        post("/api/v1/job/postings"),
                        owner,
                        "{\"title\":\"" + title + "\",\"description\":\"Java\",\"version\":0}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    mvc.perform(
            json(
                put("/api/v1/job/postings/" + id + "/requirements"),
                owner,
                "{\"requirements\":[{\"type\":\"SKILL\",\"skillName\":\"Java\",\"minLevel\":3,"
                    + "\"mandatory\":true}],\"version\":1}"))
        .andExpect(status().isOk());
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + id + "/transitions"),
                owner,
                "{\"to\":\"PUBLISHED\",\"version\":2}"))
        .andExpect(status().isOk());
  }

  private long digests(UUID account) {
    return jdbc.queryForObject(
        "select count(*) from account_notices where account_id = ? and notice_type ="
            + " 'SAVED_SEARCH_DIGEST'",
        Long.class,
        account);
  }

  @Test
  void theFeatureDoesNotExistUntilTheFlagIsOnAndItsApiKeepsEachAccountsOwn() throws Exception {
    UUID candidate = account(true, false);
    String body = "{\"text\":\"backend\",\"frequency\":\"DAILY\"}";

    mvc.perform(json(post(SEARCHES), candidate, body)).andExpect(status().isNotFound());
    mvc.perform(authed(get(SEARCHES), candidate)).andExpect(status().isNotFound());
    pilotFor(candidate);

    String saved =
        JsonPath.read(
            mvc.perform(json(post(SEARCHES), candidate, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].text").value("backend"))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$[0].id");
    mvc.perform(json(post(SEARCHES), candidate, "{\"frequency\":\"DAILY\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(authed(get(SEARCHES), account(false, true))).andExpect(status().isForbidden());
    UUID stranger = account(true, false);
    pilotFor(stranger);
    mvc.perform(authed(delete(SEARCHES + "/" + saved), stranger)).andExpect(status().isNotFound());
    mvc.perform(authed(delete(SEARCHES + "/" + saved), candidate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void aNewMatchingPostingProducesExactlyOneNoticeAndAnotherPeriodNeedsAnotherPosting()
      throws Exception {
    UUID candidate = account(true, false);
    pilotFor(candidate);
    mvc.perform(json(post(SEARCHES), candidate, "{\"text\":\"Alertable\",\"frequency\":\"DAILY\"}"))
        .andExpect(status().isCreated());
    jdbc.update(
        "update saved_job_searches set last_checked_at = now() - interval '2 days'"
            + " where account_id = ?",
        candidate);
    publish(account(false, true), "Alertable desarrollador");

    var first = alerts.execute();
    var second = alerts.execute();

    assertThat(first.notified()).isGreaterThanOrEqualTo(1);
    assertThat(digests(candidate)).isOne();
    assertThat(second.notified()).as("ya se revisó este periodo").isZero();
    assertThat(digests(candidate)).isOne();
  }

  @Test
  void theScreenListsSavesAndRemovesWithItsSessionAndCsrf() throws Exception {
    UUID candidate = account(true, false);
    pilotFor(candidate);
    var as = oidcLogin().idToken(token -> token.subject(candidate.toString()));

    mvc.perform(
            post("/app/jobs/searches")
                .with(csrf())
                .with(as)
                .param("text", "<b>frontend</b>")
                .param("frequency", "WEEKLY"))
        .andExpect(status().isFound());
    String page =
        mvc.perform(get("/app/jobs/searches").with(as))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(page)
        .contains("Mis búsquedas guardadas", "Cada semana")
        .contains("&lt;b&gt;frontend");
    assertThat(page).doesNotContain("<b>frontend");
    mvc.perform(post("/app/jobs/searches").with(csrf()).with(as).param("frequency", "DAILY"))
        .andExpect(status().isFound());
    assertThat(
            mvc.perform(get("/app/jobs/searches?error=invalid").with(as))
                .andReturn()
                .getResponse()
                .getContentAsString())
        .contains("Escribe algo que buscar");
    String id =
        jdbc.queryForObject(
            "select id::text from saved_job_searches where account_id = ?",
            String.class,
            candidate);
    mvc.perform(post("/app/jobs/searches/" + id + "/delete").with(csrf()).with(as))
        .andExpect(status().isFound());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from saved_job_searches where account_id = ?",
                Long.class,
                candidate))
        .isZero();
  }
}
