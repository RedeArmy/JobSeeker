package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TD-050 contra la cadena web real (ADR-0020): un candidato encuentra una vacante y postula, y un
 * reclutador llega a su pipeline, **solo con el navegador**. Las vacantes se crean por la API,
 * porque crear y editar desde la web todavía no tiene pantallas (TDD de job §10.3).
 */
class JobScreensIntegrationTest extends SharedIssuerIntegrationTest {

  private static final Pattern INLINE_STYLE = Pattern.compile("<[^>]+ style=");
  private static final Pattern INLINE_SCRIPT = Pattern.compile("<script>(?!</script>)");
  private static final Pattern APPLY_KEY =
      Pattern.compile("name=\"idempotencyKey\" value=\"([^\"]+)\"");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  // ---- datos, por la API con token ----

  private MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request, UUID account) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  private MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder request, UUID account, String body) {
    return api(request, account).contentType(MediaType.APPLICATION_JSON).content(body);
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

  private String draft(UUID owner, String title) throws Exception {
    String created =
        mvc.perform(
                json(
                    post("/api/v1/job/postings"),
                    owner,
                    "{\"title\":\""
                        + title
                        + "\",\"description\":\"Java y SQL\",\"modality\":\"REMOTE\","
                        + "\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(created, "$.id");
    mvc.perform(
            json(
                put("/api/v1/job/postings/" + id + "/requirements"),
                owner,
                "{\"requirements\":[{\"type\":\"SKILL\",\"skillName\":\"Java\",\"minLevel\":3,"
                    + "\"mandatory\":true}],\"version\":1}"))
        .andExpect(status().isOk());
    return id;
  }

  private void transition(UUID owner, String job, String to, int version) throws Exception {
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + job + "/transitions"),
                owner,
                "{\"to\":\"" + to + "\",\"version\":" + version + "}"))
        .andExpect(status().isOk());
  }

  private String published(UUID owner, String title) throws Exception {
    String id = draft(owner, title);
    transition(owner, id, "PUBLISHED", 2);
    return id;
  }

  private UUID candidate(boolean withCv) throws Exception {
    UUID id = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                id,
                "{\"fullName\":\"Ana Vacantes\",\"headline\":\"Backend\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\"ana.vacantes@example.test\",\"version\":0}"))
        .andExpect(status().isCreated());
    if (withCv) {
      jdbc.update(
          "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
              + " file_type, size_bytes, sha256, is_current, uploaded_at)"
              + " select ?, id, ?, 'cv.pdf', 'PDF', 10, repeat('a', 64), true, now()"
              + " from candidate_profiles where account_id = ?",
          UUID.randomUUID(),
          "cv/" + UUID.randomUUID(),
          id);
    }
    return id;
  }

  // ---- pantallas, con la sesión web ----

  private static OidcLoginRequestPostProcessor as(UUID subject) {
    return oidcLogin().idToken(token -> token.subject(subject.toString()));
  }

  private String screen(MockHttpServletRequestBuilder request, UUID account, ResultMatcher expected)
      throws Exception {
    return mvc.perform(request.with(as(account)))
        .andExpect(expected)
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private String apply(UUID candidate, String job, String key, ResultMatcher expected)
      throws Exception {
    return screen(
        post("/app/jobs/" + job + "/application").with(csrf()).param("idempotencyKey", key),
        candidate,
        expected);
  }

  private static String keyIn(String page) {
    Matcher m = APPLY_KEY.matcher(page);
    assertThat(m.find()).as("la página ofrece postular").isTrue();
    return m.group(1);
  }

  private static void assertSafe(String html) {
    assertThat(html).doesNotContainPattern(INLINE_STYLE).doesNotContainPattern(INLINE_SCRIPT);
  }

  // ---- el candidato ----

  @Test
  void aCandidateFindsAPostingAppliesOnceAndSeesItInTheirApplications() throws Exception {
    String job = published(account(false, true), "Backend Navegador");
    UUID candidate = candidate(true);

    String list = screen(get("/app/jobs"), candidate, status().isOk());
    assertThat(list).contains("Backend Navegador", "Remoto");
    assertSafe(list);

    String detail = screen(get("/app/jobs/" + job), candidate, status().isOk());
    assertThat(detail).contains("Java y SQL", "Java (nivel 3 de 4 como mínimo) · obligatorio");
    assertSafe(detail);
    String key = keyIn(detail);

    String done = apply(candidate, job, key, status().isOk());
    assertThat(done).contains("Postulación enviada").doesNotContain("<html");
    // Un doble clic reenvía la misma clave: misma postulación, sin error.
    assertThat(apply(candidate, job, key, status().isOk())).contains("Postulación enviada");
    // Otra clave, después de recargar, ya es una segunda postulación: se rechaza.
    assertThat(
            apply(candidate, job, UUID.randomUUID().toString(), status().isUnprocessableContent()))
        .contains("Ya postulaste", "/app/applications")
        .doesNotContain("<form");

    assertThat(screen(get("/app/applications"), candidate, status().isOk()))
        .contains("Backend Navegador", "Recibida");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from applications where candidate_account_id = ?",
                Long.class,
                candidate))
        .isOne();
  }

  @Test
  void withoutACvTheCandidateIsToldWhatIsMissingAndWhereToFixIt() throws Exception {
    String job = published(account(false, true), "Sin CV");
    UUID candidate = candidate(false);

    String errors =
        apply(
            candidate,
            job,
            keyIn(screen(get("/app/jobs/" + job), candidate, status().isOk())),
            status().isUnprocessableContent());

    assertThat(errors).contains("Antes de postular te falta", "Un CV subido", "/app/candidate-cv");
  }

  // BR-JOB-11 y BR-JOB-10: un borrador no existe para el candidato; una cerrada se ve sin postular.
  @Test
  void aDraftDoesNotExistAndAClosedPostingIsShownWithoutTheApplyForm() throws Exception {
    UUID recruiter = account(false, true);
    String draft = draft(recruiter, "Borrador oculto");
    String closed = published(recruiter, "Ya cerrada");
    transition(recruiter, closed, "CLOSED", 3);
    UUID candidate = candidate(true);

    assertThat(screen(get("/app/jobs/" + draft), candidate, status().isNotFound()))
        .contains("No encontramos esa vacante");
    assertThat(screen(get("/app/jobs"), candidate, status().isOk()))
        .doesNotContain("Borrador oculto");
    assertThat(screen(get("/app/jobs/" + closed), candidate, status().isOk()))
        .contains("ya no recibe postulaciones")
        .doesNotContain("idempotencyKey");
    // Si se envía igual (una pestaña vieja), `ats` lo vuelve a comprobar.
    assertThat(
            apply(
                candidate, closed, UUID.randomUUID().toString(), status().isUnprocessableContent()))
        .contains("dejó de recibir postulaciones");
  }

  // ---- el reclutador ----

  @Test
  void theRecruiterListsTheirPostingsAndReachesThePipelineOfOne() throws Exception {
    UUID recruiter = account(false, true);
    String draft = draft(recruiter, "Mi borrador");
    String job = published(recruiter, "Mi publicada");
    UUID candidate = candidate(true);
    apply(
        candidate,
        job,
        keyIn(screen(get("/app/jobs/" + job), candidate, status().isOk())),
        status().isOk());

    String mine = screen(get("/app/jobs/mine"), recruiter, status().isOk());
    assertThat(mine)
        .contains("Mi borrador", "Borrador", "Mi publicada", "Publicada")
        .contains("/app/jobs/" + job + "/pipeline")
        .doesNotContain("/app/jobs/" + draft + "/pipeline");
    assertSafe(mine);

    String own = screen(get("/app/jobs/" + job), recruiter, status().isOk());
    assertThat(own).contains("Ver el pipeline").doesNotContain("idempotencyKey");
    assertThat(screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk()))
        .contains("Recibida (1)", "Ana Vacantes");
  }

  @Test
  void eachListingNeedsItsCapability() throws Exception {
    assertThat(screen(get("/app/jobs/mine"), account(true, false), status().isForbidden()))
        .contains("no está disponible para tu cuenta");
    assertThat(screen(get("/app/jobs"), account(false, true), status().isForbidden()))
        .contains("no está disponible para tu cuenta");
  }

  // ---- la API del listado ----

  @Test
  void theApiListsOwnPostingsWithManagementFieldsAndRejectsAnUnknownScope() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Por la API");

    mvc.perform(api(get("/api/v1/job/postings").param("scope", "MINE"), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(job))
        .andExpect(jsonPath("$.content[0].recruitingStage").value("HIRING"));
    mvc.perform(api(get("/api/v1/job/postings").param("scope", "TODO"), recruiter))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    mvc.perform(api(get("/api/v1/job/postings").param("size", "51"), account(true, false)))
        .andExpect(status().isBadRequest());
    mvc.perform(api(get("/api/v1/job/postings"), account(true, false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].recruitingStage").doesNotExist());
  }
}
