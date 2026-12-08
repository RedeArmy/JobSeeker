package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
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
