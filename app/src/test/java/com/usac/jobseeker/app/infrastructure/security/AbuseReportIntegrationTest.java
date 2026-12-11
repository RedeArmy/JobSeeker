package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * REQ-P-05 de punta a punta: una persona denuncia una vacante, un operador la atiende y `job` la
 * cierra por la bandeja. Lo que los dobles no pueden: la regla de operadores con el token real, la
 * bandeja entre módulos y las pantallas con su sesión y su CSRF.
 */
class AbuseReportIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final String REPORTS = "/api/v1/moderation/reports";
  private static final String QUEUE = "/api/v1/admin/moderation/reports";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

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

  private String published(UUID owner) throws Exception {
    String id =
        JsonPath.read(
            mvc.perform(
                    json(
                        post(POSTINGS),
                        owner,
                        "{\"title\":\"Sospechosa\",\"description\":\"Java\",\"version\":0}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    mvc.perform(
            json(
                put(POSTINGS + "/" + id + "/requirements"),
                owner,
                "{\"requirements\":[{\"type\":\"SKILL\",\"skillName\":\"Java\",\"minLevel\":3,"
                    + "\"mandatory\":true}],\"version\":1}"))
        .andExpect(status().isOk());
    mvc.perform(
            json(
                post(POSTINGS + "/" + id + "/transitions"),
                owner,
                "{\"to\":\"PUBLISHED\",\"version\":2}"))
        .andExpect(status().isOk());
    return id;
  }

  private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder put(
      String path) {
    return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path);
  }

  private String statusOf(String job) {
    return jdbc.queryForObject(
        "select status from job_postings where id = ?::uuid", String.class, job);
  }

  @Test
  void anOperatorActioningAReportClosesTheReportedPostingAndNoOneElseSeesTheQueue()
      throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID reporter = account(true, false);
    String body =
        "{\"kind\":\"JOB_POSTING\",\"targetId\":\""
            + job
            + "\",\"reason\":\"FRAUD\",\"note\":\"Cobra por postular\"}";

    mvc.perform(json(post(REPORTS), reporter, body)).andExpect(status().isAccepted());
    mvc.perform(json(post(REPORTS), reporter, body)).andExpect(status().isAccepted());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from abuse_reports where target_id = ?::uuid", Long.class, job))
        .as("repetirla no suma")
        .isOne();
    mvc.perform(json(post(REPORTS), reporter, body.replace("FRAUD", "raro")))
        .andExpect(status().isBadRequest());

    mvc.perform(authed(get(QUEUE), reporter)).andExpect(status().isNotFound());
    mvc.perform(authed(get(QUEUE), recruiter)).andExpect(status().isNotFound());
    java.util.List<String> found =
        JsonPath.read(
            mvc.perform(authed(get(QUEUE + "?size=100"), OPERATOR))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.content[?(@.targetId=='" + job + "')].id");
    String report = found.get(0);
    mvc.perform(
            json(
                post(QUEUE + "/" + report + "/resolution"),
                reporter,
                "{\"decision\":\"ACTIONED\"}"))
        .andExpect(status().isNotFound());
    assertThat(statusOf(job)).isEqualTo("PUBLISHED");

    mvc.perform(
            json(
                post(QUEUE + "/" + report + "/resolution"),
                OPERATOR,
                "{\"decision\":\"ACTIONED\",\"note\":\"fraude confirmado\"}"))
        .andExpect(status().isNoContent());
    await()
        .atMost(Duration.ofSeconds(20))
        .untilAsserted(() -> assertThat(statusOf(job)).isEqualTo("CLOSED"));

    mvc.perform(
            json(
                post(QUEUE + "/" + report + "/resolution"),
                OPERATOR,
                "{\"decision\":\"DISMISSED\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("INVALID_STATE"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from audit_log where action = 'ABUSE_REPORT_ACTIONED'",
                Long.class))
        .isPositive();
  }

  // TD-089: en la cola de atendidas, un perfil retirado se devuelve con un botón.
  @Test
  void theOperatorReturnsARemovedProfileFromTheActionedQueue() throws Exception {
    UUID owner = account(true, false);
    jdbc.update(
        "insert into candidate_profiles (id, account_id, contact_email) values (?, ?, 'a@b.co')",
        UUID.randomUUID(),
        owner);
    UUID profile =
        jdbc.queryForObject(
            "select id from candidate_profiles where account_id = ?", UUID.class, owner);
    UUID reporter = account(true, false);
    mvc.perform(
            json(
                post(REPORTS),
                reporter,
                "{\"kind\":\"PROFILE\",\"targetId\":\"" + profile + "\",\"reason\":\"OTHER\"}"))
        .andExpect(status().isAccepted());
    java.util.List<String> found =
        JsonPath.read(
            mvc.perform(authed(get(QUEUE + "?size=100"), OPERATOR))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.content[?(@.targetId=='" + profile + "')].id");
    mvc.perform(
            json(
                post(QUEUE + "/" + found.get(0) + "/resolution"),
                OPERATOR,
                "{\"decision\":\"ACTIONED\"}"))
        .andExpect(status().isNoContent());
    var operator = oidcLogin().idToken(token -> token.subject(OPERATOR.toString()));

    assertThat(
            mvc.perform(get("/app/operator/reports").param("status", "ACTIONED").with(operator))
                .andReturn()
                .getResponse()
                .getContentAsString())
        .contains("Devolver a los sugeridos", profile.toString());
    assertThat(
            mvc.perform(get("/app/operator/reports").param("status", "OPEN").with(operator))
                .andReturn()
                .getResponse()
                .getContentAsString())
        .doesNotContain("Devolver a los sugeridos");

    var asStranger = oidcLogin().idToken(token -> token.subject(owner.toString()));
    mvc.perform(
            post("/app/operator/profiles/" + profile + "/restoration")
                .with(csrf())
                .with(asStranger))
        .andExpect(status().isNotFound());
    mvc.perform(
            post("/app/operator/profiles/" + profile + "/restoration").with(csrf()).with(operator))
        .andExpect(status().isFound())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string("Location", "/app/operator/reports?status=ACTIONED"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from candidate_profile_moderation where candidate_profile_id = ?",
                Long.class,
                profile))
        .isZero();
    // Un doble clic no es un error.
    mvc.perform(
            post("/app/operator/profiles/" + profile + "/restoration").with(csrf()).with(operator))
        .andExpect(status().isFound());
  }

  @Test
  void theScreensTakeAReportAndShowItToTheOperator() throws Exception {
    UUID reporter = account(true, false);
    String job = published(account(false, true));
    var as = oidcLogin().idToken(token -> token.subject(reporter.toString()));

    String form =
        mvc.perform(get("/app/report").param("kind", "JOB_POSTING").param("target", job).with(as))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(form).contains("<span>esta vacante</span>", "Enviar denuncia", "Fraude o estafa");
    String thanks =
        mvc.perform(
                post("/app/report")
                    .with(csrf())
                    .with(as)
                    .param("kind", "JOB_POSTING")
                    .param("target", job)
                    .param("reason", "FALSE_DATA")
                    .param("note", "<b>mentira</b>"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(thanks).contains("recibimos tu denuncia");

    var operator = oidcLogin().idToken(token -> token.subject(OPERATOR.toString()));
    String queue =
        mvc.perform(get("/app/operator/reports").with(operator))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(queue)
        .contains("Denuncias de abuso", "Datos falsos", job)
        .contains("&lt;b&gt;mentira")
        .doesNotContain("<b>mentira");
    mvc.perform(get("/app/operator/reports").with(as)).andExpect(status().isNotFound());
    mvc.perform(
            post("/app/operator/reports/" + UUID.randomUUID() + "/resolution")
                .with(csrf())
                .with(as)
                .param("decision", "ACTIONED"))
        .andExpect(status().isNotFound());
  }
}
