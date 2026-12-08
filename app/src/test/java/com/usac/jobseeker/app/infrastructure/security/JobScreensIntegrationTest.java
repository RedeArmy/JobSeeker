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
 * salvo las que prueban crear y gestionar desde la web (TDD de job §10.4).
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

  // ---- crear y gestionar en la web (TDD de job §10.4) ----

  private static final Pattern VERSION_FIELD = Pattern.compile("name=\"version\" value=\"(\\d+)\"");

  private static String versionIn(String html) {
    Matcher m = VERSION_FIELD.matcher(html);
    assertThat(m.find()).as("la pantalla lleva la versión").isTrue();
    return m.group(1);
  }

  private String createdInTheWeb(UUID recruiter, String title) throws Exception {
    String location =
        mvc.perform(
                post("/app/jobs")
                    .with(as(recruiter))
                    .with(csrf())
                    .param("title", title)
                    .param("description", "Primera línea\r\nSegunda")
                    .param("modality", "REMOTE")
                    .param("country", "")
                    .param("salaryMin", "")
                    .param("salaryMax", "")
                    .param("salaryCurrency", "")
                    .param("salaryPeriod", ""))
            .andExpect(status().isNoContent())
            .andReturn()
            .getResponse()
            .getHeader("HX-Redirect");
    assertThat(location).matches("/app/jobs/[0-9a-f-]{36}/manage");
    return location.substring("/app/jobs/".length(), location.lastIndexOf('/'));
  }

  private String send(MockHttpServletRequestBuilder request, UUID account, ResultMatcher expected)
      throws Exception {
    String html = screen(request.with(csrf()), account, expected);
    assertSafe(html);
    return html;
  }

  private String addSkill(UUID owner, String path, String version, ResultMatcher expected)
      throws Exception {
    return send(
        post(path + "/requirements")
            .param("type", "SKILL")
            .param("skillName", "Java")
            .param("minLevel", "")
            .param("mandatory", "true")
            .param("version", version),
        owner,
        expected);
  }

  /** Un borrador creado en la web con su habilidad: lo que hace falta para publicarlo. */
  private record Draft(String id, String path, String version) {}

  private Draft draftWithSkill(UUID recruiter, String title) throws Exception {
    String job = createdInTheWeb(recruiter, title);
    String path = "/app/jobs/" + job;
    return new Draft(job, path, versionIn(addSkill(recruiter, path, "1", status().isOk())));
  }

  private String move(UUID owner, String path, String to, String version, ResultMatcher expected)
      throws Exception {
    return send(
        post(path + "/transitions").param("to", to).param("version", version), owner, expected);
  }

  @Test
  void aRecruiterCreatesADraftOnlyWithTheBrowser() throws Exception {
    UUID recruiter = account(false, true);
    assertThat(screen(get("/app/jobs/mine"), recruiter, status().isOk())).contains("/app/jobs/new");
    String form = screen(get("/app/jobs/new"), recruiter, status().isOk());
    assertThat(form).contains("Nueva vacante", "Crear borrador", "Híbrido");
    assertSafe(form);

    String job = createdInTheWeb(recruiter, "Creada en la web");
    String path = "/app/jobs/" + job;
    String page = screen(get(path + "/manage"), recruiter, status().isOk());

    assertThat(page).contains("Creada en la web", "Borrador", "Publicar", "Eliminar la vacante");
    assertSafe(page);
    assertThat(
            jdbc.queryForObject(
                "select description from job_postings where id = ?::uuid", String.class, job))
        .isEqualTo("Primera línea\nSegunda");
    // BR-JOB-02: sin requisito estructurado no se publica.
    assertThat(move(recruiter, path, "PUBLISHED", "1", status().isUnprocessableContent()))
        .contains("al menos una habilidad")
        .doesNotContain("<html");
  }

  @Test
  void requirementsAreAddedAndRemovedOneAtATimeOverTheVersionBeingSeen() throws Exception {
    UUID recruiter = account(false, true);
    String path = "/app/jobs/" + createdInTheWeb(recruiter, "Con requisitos");

    String withSkill = addSkill(recruiter, path, "1", status().isOk());
    assertThat(withSkill).contains("Requisitos actualizados.", "Java · obligatorio");
    String version = versionIn(withSkill);
    assertThat(addSkill(recruiter, path, version, status().isUnprocessableContent()))
        .contains("Ese requisito ya está en la lista.");
    assertThat(addSkill(recruiter, path, "1", status().isConflict())).contains("Recarga");

    String years =
        send(
            post(path + "/requirements")
                .param("type", "EXPERIENCE_YEARS")
                .param("minYears", "2")
                .param("version", version),
            recruiter,
            status().isOk());
    assertThat(years).contains("2 años de experiencia como mínimo");
    assertThat(
            send(
                delete(path + "/requirements/1").param("version", versionIn(years)),
                recruiter,
                status().isOk()))
        .doesNotContain("2 años de experiencia");
  }

  @Test
  void theDataIsSavedAndAnUnreadableNumberIsExplained() throws Exception {
    UUID recruiter = account(false, true);
    Draft draft = draftWithSkill(recruiter, "Editable");

    String saved =
        send(
            put(draft.path() + "/details")
                .param("title", "Título nuevo")
                .param("description", "Java y SQL")
                .param("salaryMin", "1000")
                .param("salaryCurrency", "USD")
                .param("salaryPeriod", "MONTH")
                .param("version", draft.version()),
            recruiter,
            status().isOk());

    assertThat(saved).contains("Datos guardados.", "Título nuevo");
    assertThat(
            send(
                put(draft.path() + "/details")
                    .param("title", "Título nuevo")
                    .param("description", "Java")
                    .param("salaryMin", "mucho")
                    .param("version", versionIn(saved)),
                recruiter,
                status().isUnprocessableContent()))
        .contains("Revisa los valores");
  }

  @Test
  void aPostingIsPublishedPausedAndClosedOnlyWithTheBrowser() throws Exception {
    UUID recruiter = account(false, true);
    Draft draft = draftWithSkill(recruiter, "Con ciclo de vida");
    String path = draft.path();

    String published = move(recruiter, path, "PUBLISHED", draft.version(), status().isOk());
    assertThat(published).contains("La vacante quedó publicada.", "Cerrar la vacante");
    // Publicada, no puede quedarse sin habilidad ni formación.
    assertThat(
            send(
                delete(path + "/requirements/0").param("version", versionIn(published)),
                recruiter,
                status().isUnprocessableContent()))
        .contains("al menos una habilidad");

    String paused =
        send(
            put(path + "/accepting")
                .param("accepting", "false")
                .param("version", versionIn(published)),
            recruiter,
            status().isOk());
    assertThat(paused).contains("en pausa", "Reanudar postulaciones");
    String reviewing =
        send(
            put(path + "/stage").param("stage", "REVIEWING").param("version", versionIn(paused)),
            recruiter,
            status().isOk());
    assertThat(reviewing).contains("revisando postulantes", "Volver a contratar");

    String closed = move(recruiter, path, "CLOSED", versionIn(reviewing), status().isOk());
    assertThat(closed).contains("Reabrir").doesNotContain("Pausar postulaciones");
    assertThat(
            send(
                delete(path).param("version", versionIn(closed)),
                recruiter,
                status().isUnprocessableContent()))
        .contains("no permite esa acción");
    assertThat(screen(get(path), recruiter, status().isOk())).contains(path + "/manage");
  }

  @Test
  void onlyWhoManagesThePostingReachesItsManagement() throws Exception {
    UUID owner = account(false, true);
    String job = createdInTheWeb(owner, "Ajena");
    String path = "/app/jobs/" + job;
    UUID other = account(false, true);

    assertThat(screen(get(path + "/manage"), other, status().isNotFound()))
        .contains("No encontramos esa vacante");
    addSkill(other, path, "1", status().isNotFound());
    send(delete(path).param("version", "1"), other, status().isNotFound());
    assertThat(screen(get("/app/jobs/new"), account(true, false), status().isForbidden()))
        .contains("no está disponible para tu cuenta");

    // Un borrador sí se elimina, y vuelve al listado propio.
    assertThat(
            mvc.perform(delete(path).param("version", "1").with(as(owner)).with(csrf()))
                .andExpect(status().isNoContent())
                .andReturn()
                .getResponse()
                .getHeader("HX-Redirect"))
        .isEqualTo("/app/jobs/mine");
    screen(get(path + "/manage"), owner, status().isNotFound());
  }

  // BR-JOB-22: sin verificar hay un tope de publicadas (2 en estas pruebas).
  @Test
  void thePublishingCapIsExplainedOnTheScreen() throws Exception {
    UUID recruiter = account(false, true);
    published(recruiter, "Una");
    published(recruiter, "Dos");
    String path = "/app/jobs/" + createdInTheWeb(recruiter, "Tres");
    String ready = addSkill(recruiter, path, "1", status().isOk());

    assertThat(
            send(
                post(path + "/transitions")
                    .param("to", "PUBLISHED")
                    .param("version", versionIn(ready)),
                recruiter,
                status().isUnprocessableContent()))
        .contains("sin verificar");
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
    mvc.perform(api(get("/api/v1/job/postings").param("scope", "ALL"), recruiter))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    mvc.perform(api(get("/api/v1/job/postings").param("size", "51"), account(true, false)))
        .andExpect(status().isBadRequest());
    mvc.perform(api(get("/api/v1/job/postings"), account(true, false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].recruitingStage").doesNotExist());
  }

  // ---- solicitudes de información (BR-FUP-01 a 05) ----

  @Test
  void theRecruiterAsksFromTheDetailAndTheCandidateAnswersFromTheirs() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Soporte Nocturno");
    UUID candidate = candidate(true);
    apply(
        candidate,
        job,
        keyIn(screen(get("/app/jobs/" + job), candidate, status().isOk())),
        status().isOk());
    UUID application =
        jdbc.queryForObject(
            "select id from applications where candidate_account_id = ?", UUID.class, candidate);
    String recruiterSide = "/app/pipeline/applications/" + application + "/follow-ups";

    assertThat(screen(get("/app/pipeline/applications/" + application), recruiter, status().isOk()))
        .contains(recruiterSide);
    String empty = screen(get(recruiterSide), recruiter, status().isOk());
    assertSafe(empty);
    assertThat(empty).contains("Todavía no le pediste información adicional.");
    screen(
        post(recruiterSide)
            .with(csrf())
            .param("prompt", "¿Qué turno?", "", "")
            .param("type", "SINGLE_CHOICE", "TEXT", "TEXT")
            .param("options", "una opción", "", "")
            .param("required", "true", "false", "false"),
        recruiter,
        status().isUnprocessableContent());
    String asked =
        screen(
            post(recruiterSide)
                .with(csrf())
                .param("prompt", "¿Qué turno?", "¿Algo más?", "")
                .param("type", "SINGLE_CHOICE", "TEXT", "TEXT")
                .param("options", "día, noche", "", "")
                .param("required", "true", "false", "false"),
            recruiter,
            status().isOk());
    assertThat(asked).contains("Solicitud enviada", "Pendiente", "¿Qué turno?");

    String candidateSide = "/app/applications/" + application + "/follow-ups";
    assertThat(screen(get("/app/applications/" + application), candidate, status().isOk()))
        .contains(candidateSide);
    String form = screen(get(candidateSide), candidate, status().isOk());
    assertSafe(form);
    assertThat(form).contains("Responder es voluntario", "name=\"answer-0\"", "noche");
    UUID followUp =
        jdbc.queryForObject(
            "select id from application_follow_up_requests where application_id = ?",
            UUID.class,
            application);
    String answers = candidateSide + "/" + followUp + "/answers";
    screen(post(answers).with(csrf()), candidate, status().isUnprocessableContent());
    assertThat(
            screen(
                post(answers).with(csrf()).param("answer-0", "noche"), candidate, status().isOk()))
        .contains("Respuesta enviada", "respondida");
    screen(
        post(answers).with(csrf()).param("answer-0", "día"),
        candidate,
        status().isUnprocessableContent());

    assertThat(screen(get(recruiterSide), recruiter, status().isOk()))
        .contains("Respondida", "noche");
    screen(get(candidateSide), account(true, false), status().isNotFound());
  }
}
