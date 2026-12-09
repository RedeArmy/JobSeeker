package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Las preguntas de postulación de punta a punta (TDD de job §10.9, sub-paso 1): la API y la
 * pantalla reales, la tabla con sus `CHECK` y la bandera `application-questions` de ADR-0033.
 */
class ApplicationQuestionsIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final String QUESTIONS =
      "{\"questions\":[{\"type\":\"SINGLE_CHOICE\",\"prompt\":\"¿Cuándo podrías empezar?\","
          + "\"required\":true,\"options\":[\"Ya\",\"En un mes\"]},"
          + "{\"prompt\":\"¿Qué nivel de inglés tienes?\",\"field\":\"LANGUAGE_PROFICIENCY\","
          + "\"fieldParameter\":\"EN\"}],\"version\":%d}";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder request, UUID who) {
    String token = KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(who.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  private MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder request, UUID who, String body) {
    return authed(request, who).contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private UUID recruiter() {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_recruiter_enabled) values (?, true)", id);
    return id;
  }

  private String draft(UUID owner) throws Exception {
    String body =
        mvc.perform(
                json(
                    post(POSTINGS),
                    owner,
                    "{\"title\":\"Backend\",\"description\":\"Servicios\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  // ADR-0033: el piloto se enciende por cuenta, como lo haría un operador.
  private void pilotFor(UUID account) throws Exception {
    String flag = "/api/v1/admin/feature-flags/application-questions";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(flag + "/accounts/" + account), OPERATOR))
        .andExpect(status().isNoContent());
  }

  @Test
  void withoutThePilotConfiguringDoesNotExistButReadingDoes() throws Exception {
    UUID owner = recruiter();
    String job = draft(owner);

    mvc.perform(json(put(POSTINGS + "/" + job + "/questions"), owner, QUESTIONS.formatted(1)))
        .andExpect(status().isNotFound());
    mvc.perform(authed(get(POSTINGS + "/" + job + "/questions"), owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.configurable").value(false))
        .andExpect(jsonPath("$.questions").isEmpty());
  }

  @Test
  void aPilotRecruiterReplacesTheQuestionsAndOnlyTheOwnerReadsThem() throws Exception {
    UUID owner = recruiter();
    String job = draft(owner);
    pilotFor(owner);

    mvc.perform(json(put(POSTINGS + "/" + job + "/questions"), owner, QUESTIONS.formatted(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(2))
        .andExpect(jsonPath("$.configurable").value(true))
        .andExpect(jsonPath("$.questions[0].options[1]").value("En un mes"))
        // BR-APPQ-14: el campo fija el tipo; el código de idioma se guarda normalizado.
        .andExpect(jsonPath("$.questions[1].type").value("SINGLE_CHOICE"))
        .andExpect(jsonPath("$.questions[1].fieldParameter").value("en"))
        .andExpect(jsonPath("$.questions[1].mappingSource").value("MANUAL"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from application_questions where job_posting_id = ?::uuid",
                Long.class,
                job))
        .isEqualTo(2);

    mvc.perform(json(put(POSTINGS + "/" + job + "/questions"), owner, QUESTIONS.formatted(1)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("STALE_STATE"));
    mvc.perform(
            json(
                put(POSTINGS + "/" + job + "/questions"),
                owner,
                "{\"questions\":[{\"type\":\"YES_NO\",\"prompt\":\"¿Sí?\",\"options\":[\"a\"]}],"
                    + "\"version\":2}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("questions[0].options"))
        .andExpect(jsonPath("$.error.details[0].code").value("FIELD_NOT_FOR_TYPE"));
    UUID stranger = recruiter();
    pilotFor(stranger);
    mvc.perform(authed(get(POSTINGS + "/" + job + "/questions"), stranger))
        .andExpect(status().isNotFound());
  }

  // BR-APPQ-10/11: la semilla está en la bolsa, una copia recuerda su origen y el operador mantiene
  // la bolsa sin que cambien las copias.
  @Test
  void aRecruiterCopiesFromTheSeededBankAndAnOperatorMaintainsIt() throws Exception {
    UUID owner = recruiter();
    String job = draft(owner);
    pilotFor(owner);
    String bank =
        mvc.perform(authed(get("/api/v1/job/standard-questions"), owner))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String motivation =
        JsonPath.<List<String>>read(
                bank, "$[?(@.prompt == '¿Por qué te interesa este puesto?')].id")
            .getFirst();

    mvc.perform(
            json(
                put(POSTINGS + "/" + job + "/questions"),
                owner,
                "{\"questions\":[{\"type\":\"TEXT\",\"prompt\":\"¿Por qué esta vacante?\","
                    + "\"origin\":\"STANDARD\",\"originId\":\""
                    + motivation
                    + "\"}],\"version\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions[0].origin").value("STANDARD"))
        .andExpect(jsonPath("$.questions[0].originId").value(motivation));

    String admin = "/api/v1/admin/standard-questions";
    mvc.perform(
            json(
                post(admin),
                OPERATOR,
                "{\"category\":\"OTHER\",\"type\":\"YES_NO\",\"prompt\":\"¿Tienes"
                    + " vehículo?\"}"))
        .andExpect(status().isNotFound());
    pilotFor(OPERATOR);
    String created =
        mvc.perform(
                json(
                    post(admin),
                    OPERATOR,
                    "{\"category\":\"OTHER\",\"type\":\"YES_NO\",\"prompt\":\"¿Tienes"
                        + " vehículo?\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.source").value("OPERATOR"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(created, "$.id");
    mvc.perform(json(post(admin + "/" + id + "/retirement"), OPERATOR, "{\"version\":0}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
    mvc.perform(authed(get("/api/v1/job/standard-questions"), owner))
        .andExpect(jsonPath("$[?(@.id == '" + id + "')]").isEmpty());
    mvc.perform(authed(get(admin), owner)).andExpect(status().isNotFound());
    mvc.perform(authed(get(admin), OPERATOR))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.configurable").value(true))
        .andExpect(jsonPath("$.questions[?(@.id == '" + id + "')].active").value(false));
    assertThat(
            jdbc.queryForList(
                "select action from audit_log where target_id = ?::uuid", String.class, id))
        .containsExactlyInAnyOrder("STANDARD_QUESTION_CREATED", "STANDARD_QUESTION_RETIRED");
    var session = oidcLogin().idToken(t -> t.subject(OPERATOR.toString()));
    mvc.perform(get("/app/operator/standard-questions").with(session))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("¿Tienes vehículo?")))
        .andExpect(content().string(Matchers.containsString("Devolver a la bolsa")));
  }

  private void joins(UUID account, String company) throws Exception {
    mvc.perform(json(post("/api/v1/me/company"), account, "{\"companyName\":\"" + company + "\"}"))
        .andExpect(status().isAccepted());
    mvc.perform(
            authed(post("/api/v1/admin/company-memberships/" + account + "/approval"), OPERATOR))
        .andExpect(status().isNoContent());
  }

  // BR-APPQ-12: sin empresa la bolsa es personal; al aprobarse la pertenencia, `auth` publica
  // `company.member_joined` y la bandeja real la pasa a la empresa, donde la usan sus miembros.
  @Test
  void personalSavedQuestionsMoveToTheCompanyAndItsMembersCopyThem() throws Exception {
    UUID ana = recruiter();
    UUID beto = recruiter();
    pilotFor(ana);
    pilotFor(beto);
    String saved =
        mvc.perform(
                json(
                    post("/api/v1/job/saved-questions"),
                    ana,
                    "{\"question\":{\"type\":\"TEXT\",\"prompt\":\"¿Qué te motiva?\"}}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(saved, "$.id");
    mvc.perform(authed(get("/api/v1/job/saved-questions"), ana))
        .andExpect(jsonPath("$.company").value(false))
        .andExpect(jsonPath("$.questions[0].question.prompt").value("¿Qué te motiva?"));
    mvc.perform(authed(get("/api/v1/job/saved-questions"), beto))
        .andExpect(jsonPath("$.questions").isEmpty());

    String company = "Acme " + UUID.randomUUID();
    joins(ana, company);
    joins(beto, company);
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () ->
                assertThat(
                        jdbc.queryForObject(
                            "select company_id is not null from saved_questions where id = ?::uuid",
                            Boolean.class,
                            id))
                    .isTrue());

    mvc.perform(authed(get("/api/v1/job/saved-questions"), beto))
        .andExpect(jsonPath("$.company").value(true))
        .andExpect(jsonPath("$.questions[0].id").value(id));
    String job = draft(beto);
    mvc.perform(
            json(
                put(POSTINGS + "/" + job + "/questions"),
                beto,
                "{\"questions\":[{\"type\":\"TEXT\",\"prompt\":\"¿Qué te motiva?\","
                    + "\"origin\":\"SAVED\",\"originId\":\""
                    + id
                    + "\"}],\"version\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.questions[0].origin").value("SAVED"));
    mvc.perform(
            delete("/api/v1/job/saved-questions/" + id + "?version=0").header("Authorization", "x"))
        .andExpect(status().isUnauthorized());
    mvc.perform(authed(delete("/api/v1/job/saved-questions/" + id + "?version=0"), beto))
        .andExpect(status().isConflict());
    mvc.perform(authed(delete("/api/v1/job/saved-questions/" + id + "?version=1"), beto))
        .andExpect(status().isNoContent());
    // La vacante conserva su copia aunque la guardada ya no exista (BR-APPQ-11).
    mvc.perform(authed(get(POSTINGS + "/" + job + "/questions"), beto))
        .andExpect(jsonPath("$.questions[0].originId").value(id));
  }

  // La pantalla usa los mismos casos de uso: añadir, subir y quitar repintan la gestión entera.
  @Test
  void theManageScreenAddsMovesAndRemovesQuestions() throws Exception {
    UUID owner = recruiter();
    String job = draft(owner);
    pilotFor(owner);
    var session = oidcLogin().idToken(t -> t.subject(owner.toString()));
    String base = "/app/jobs/" + job + "/questions";

    mvc.perform(get("/app/jobs/" + job + "/manage").with(session))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Preguntas de postulación")))
        .andExpect(content().string(Matchers.containsString("Pregunta propia")));
    mvc.perform(
            post(base)
                .with(session)
                .with(csrf())
                .param("type", "TEXT")
                .param("prompt", "¿Por qué te interesa?")
                .param("version", "1"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Pregunta añadida.")));
    mvc.perform(
            post(base)
                .with(session)
                .with(csrf())
                .param("field", "YEARS_OF_EXPERIENCE")
                .param("prompt", "¿Cuántos años de experiencia tienes?")
                .param("required", "true")
                .param("version", "2"))
        .andExpect(status().isOk())
        .andExpect(
            content().string(Matchers.containsString("Se prellena con años de experiencia")));
    mvc.perform(put(base + "/1/up").with(session).with(csrf()).param("version", "3"))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select prompt from application_questions where job_posting_id = ?::uuid"
                    + " and position = 0",
                String.class,
                job))
        .isEqualTo("¿Cuántos años de experiencia tienes?");
    mvc.perform(delete(base + "/0").with(session).with(csrf()).param("version", "4"))
        .andExpect(status().isOk());
    mvc.perform(
            post(base)
                .with(session)
                .with(csrf())
                .param("type", "SINGLE_CHOICE")
                .param("prompt", "¿Turno?")
                .param("options", "Mañana")
                .param("version", "5"))
        .andExpect(status().isUnprocessableContent())
        .andExpect(
            content()
                .string(
                    Matchers.containsString(
                        "Una pregunta de opción lleva de 2 a 10 opciones distintas")));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from application_questions where job_posting_id = ?::uuid",
                Long.class,
                job))
        .isEqualTo(1);
  }
}
