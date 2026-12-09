package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * La sugerencia del vínculo de una pregunta de punta a punta (BR-APPQ-04, TDD de job §10.9,
 * sub-paso 5): `job` pide al puerto que `matching` implementa, el Ollama falso responde y el
 * reclutador acepta desde la pantalla. El falso da el mismo vector a todo, así que todos los campos
 * empatan con coseno 1: aquí se prueba el camino, no la calidad de la sugerencia.
 */
class QuestionLinkSuggestionIntegrationTest extends ManualOutboxIntegrationTest {

  private static final String SUGGESTIONS = "/api/v1/job/question-link-suggestions";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  private MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder request, UUID who, String body) {
    String token = KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(who.toString()).build();
    return request
        .header("Authorization", "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body);
  }

  private UUID recruiter() {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_recruiter_enabled) values (?, true)", id);
    return id;
  }

  private void pilotFor(UUID account) throws Exception {
    String flag = "/api/v1/admin/feature-flags/application-questions";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(json(put(flag + "/accounts/" + account), OPERATOR, ""))
        .andExpect(status().isNoContent());
  }

  @Test
  void theApiSuggestsOnlyForPilotRecruiters() throws Exception {
    UUID owner = recruiter();
    String body = "{\"prompt\":\"¿Cuántos años llevas programando?\"}";

    mvc.perform(json(post(SUGGESTIONS), owner, body)).andExpect(status().isNotFound());
    pilotFor(owner);

    mvc.perform(json(post(SUGGESTIONS), owner, body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.available").value(true))
        .andExpect(jsonPath("$.suggestions.length()").value(3))
        .andExpect(jsonPath("$.suggestions[0].similarity").value(Matchers.closeTo(1.0, 1e-6)));
    mvc.perform(json(post(SUGGESTIONS), owner, "{\"prompt\":\" \"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void theRecruiterAcceptsASuggestionFromTheManageScreen() throws Exception {
    UUID owner = recruiter();
    pilotFor(owner);
    String created =
        mvc.perform(
                json(
                    post("/api/v1/job/postings"),
                    owner,
                    "{\"title\":\"Backend\",\"description\":\"Servicios\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String job = JsonPath.read(created, "$.id");
    var session = oidcLogin().idToken(t -> t.subject(owner.toString()));
    String base = "/app/jobs/" + job + "/questions";
    mvc.perform(
            post(base)
                .with(session)
                .with(csrf())
                .param("type", "TEXT")
                .param("prompt", "¿Cuál es tu pretensión salarial?")
                .param("version", "1"))
        .andExpect(status().isOk());

    mvc.perform(post(base + "/0/link-suggestions").with(session).with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Vincular a «")));
    mvc.perform(
            put(base + "/0/link")
                .with(session)
                .with(csrf())
                .param("field", "SALARY_EXPECTATION")
                .param("version", "2"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Pregunta vinculada al perfil.")));

    Map<String, Object> stored =
        jdbc.queryForMap(
            "select question_type, profile_field, mapping_source from application_questions"
                + " where job_posting_id = ?::uuid",
            job);
    assertThat(stored)
        .containsEntry("question_type", "NUMBER")
        .containsEntry("profile_field", "SALARY_EXPECTATION")
        .containsEntry("mapping_source", "AI_SUGGESTED_ACCEPTED");
  }
}
