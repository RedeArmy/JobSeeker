package com.usac.jobseeker.app.infrastructure.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Sub-paso 4 del TDD de job §10.9 de punta a punta: el formulario que arma `job` con el perfil de
 * `cv`, el envío en `ats` con su huella y el origen de cada respuesta decidido en el servidor, y lo
 * que ven el reclutador y el candidato (TDD de ats y tracker §10.6).
 */
class ApplicationFormIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final String ERROR_CODE = "$.error.code";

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

  // Publicada con dos preguntas: una vinculada a la modalidad y una propia obligatoria.
  private String publishedWithQuestions(UUID owner) throws Exception {
    String body =
        mvc.perform(
                json(
                    post(POSTINGS),
                    owner,
                    "{\"title\":\"Backend\",\"description\":\"Java\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(body, "$.id");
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
    mvc.perform(
            json(
                put(POSTINGS + "/" + id + "/questions"),
                owner,
                "{\"questions\":[{\"prompt\":\"¿Qué modalidad buscas?\","
                    + "\"field\":\"DESIRED_MODALITY\",\"required\":true},"
                    + "{\"type\":\"TEXT\",\"prompt\":\"¿Por qué esta vacante?\",\"required\":true}"
                    + "],\"version\":3}"))
        .andExpect(status().isOk());
    return id;
  }

  private UUID candidate() throws Exception {
    UUID id = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                id,
                "{\"fullName\":\"Ana Ejemplo\",\"headline\":\"Backend\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\"ana@example.test\",\"desiredModality\":\"REMOTE\","
                    + "\"version\":0}"))
        .andExpect(status().isCreated());
    jdbc.update(
        "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
            + " file_type, size_bytes, sha256, is_current, uploaded_at)"
            + " select ?, id, ?, 'cv.pdf', 'PDF', 10, repeat('a', 64), true, now()"
            + " from candidate_profiles where account_id = ?",
        UUID.randomUUID(),
        "cv/" + UUID.randomUUID(),
        id);
    return id;
  }

  private void pilotFor(UUID account) throws Exception {
    String flag = "/api/v1/admin/feature-flags/application-questions";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(flag + "/accounts/" + account), OPERATOR))
        .andExpect(status().isNoContent());
  }

  private MockHttpServletRequestBuilder submit(UUID candidate, String job, String body) {
    return json(post("/api/v1/ats/jobs/" + job + "/applications"), candidate, body);
  }

  @Test
  void theCandidateAnswersTheFormAndTheRecruiterSeesEachAnswerWithItsOrigin() throws Exception {
    UUID owner = account(false, true);
    pilotFor(owner);
    String job = publishedWithQuestions(owner);
    UUID ana = candidate();

    String form =
        mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/application-form"), ana))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.questions[0].options[0]").value("REMOTE"))
            .andExpect(jsonPath("$.questions[0].prefilled[0]").value("REMOTE"))
            .andExpect(jsonPath("$.questions[1].prefilled").isEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String fingerprint = JsonPath.read(form, "$.fingerprint");

    // BR-APPQ-13: sin el formulario, o con otra huella, no se guarda nada.
    mvc.perform(authed(post("/api/v1/ats/jobs/" + job + "/applications"), ana))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("STALE_STATE"));
    // BR-APPQ-06: lo prellenado se confirma; BR-APPQ-02: lo obligatorio se responde.
    mvc.perform(
            submit(
                ana,
                job,
                "{\"fingerprint\":\""
                    + fingerprint
                    + "\",\"answers\":[{\"position\":0,\"values\":[\"REMOTE\"]}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.error.details[*].field", Matchers.hasItems("answers[0]", "answers[1]")));

    String sent =
        mvc.perform(
                submit(
                    ana,
                    job,
                    "{\"fingerprint\":\""
                        + fingerprint
                        + "\",\"answers\":[{\"position\":0,\"values\":[\"REMOTE\"],"
                        + "\"confirmed\":true},{\"position\":1,\"values\":[\"Me gusta Java\"]}]}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String application = JsonPath.read(sent, "$.id");

    // BR-APPQ-09: el reclutador ve la pregunta, la respuesta y de dónde salió.
    mvc.perform(authed(get("/api/v1/ats/applications/" + application), owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.answers[0].source").value("AUTO_FILLED_FROM_PROFILE"))
        .andExpect(jsonPath("$.answers[1].prompt").value("¿Por qué esta vacante?"))
        .andExpect(jsonPath("$.answers[1].value[0]").value("Me gusta Java"))
        .andExpect(jsonPath("$.answers[1].source").value("CANDIDATE_PROVIDED"));

    // El candidato ve sus respuestas en el detalle de su postulación.
    mvc.perform(
            get("/app/applications/" + application)
                .with(oidcLogin().idToken(t -> t.subject(ana.toString()))))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Tus respuestas al postular")))
        .andExpect(content().string(Matchers.containsString("Tomada de tu perfil")));
  }

  // La pantalla de la vacante carga el formulario de `tracker` y lo envía con sus campos.
  @Test
  void theScreenShowsTheFormAndSubmitsIt() throws Exception {
    UUID owner = account(false, true);
    pilotFor(owner);
    String job = publishedWithQuestions(owner);
    UUID ana = candidate();
    var session = oidcLogin().idToken(t -> t.subject(ana.toString()));

    String html =
        mvc.perform(
                get("/app/jobs/" + job + "/application-form")
                    .param("idempotencyKey", "clave-1")
                    .with(session))
            .andExpect(status().isOk())
            .andExpect(content().string(Matchers.containsString("Confirmo esta respuesta")))
            .andExpect(content().string(Matchers.containsString("Remoto")))
            .andReturn()
            .getResponse()
            .getContentAsString();
    var found =
        java.util.regex.Pattern.compile("name=\"fingerprint\" value=\"([0-9a-f]+)\"").matcher(html);
    org.junit.jupiter.api.Assertions.assertTrue(found.find());
    String fingerprint = found.group(1);

    mvc.perform(
            post("/app/jobs/" + job + "/application")
                .with(session)
                .with(csrf())
                .param("idempotencyKey", "clave-1")
                .param("fingerprint", fingerprint)
                .param("a0", "REMOTE")
                .param("a1", "Me interesa"))
        .andExpect(status().isUnprocessableContent())
        .andExpect(content().string(Matchers.containsString("Pregunta 1: confirma")));
    mvc.perform(
            post("/app/jobs/" + job + "/application")
                .with(session)
                .with(csrf())
                .param("idempotencyKey", "clave-1")
                .param("fingerprint", fingerprint)
                .param("a0", "REMOTE")
                .param("c0", "true")
                .param("a1", "Me interesa"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Postulación enviada")));
  }
}
