package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesCommand;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** La medición de producto contra las cadenas reales (REQ-P-07, tdd/product-measurement.md). */
class ProductMeasurementIntegrationTest extends SharedIssuerIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private UnlinkSurveyResponsesUseCase unlink;

  @BeforeEach
  void theOperatorExists() {
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled) values (?, true) on conflict do nothing",
        OPERATOR);
  }

  private UUID accountOfAge(int days) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled, created_at)"
            + " values (?, true, now() - make_interval(days => ?))",
        id,
        days);
    return id;
  }

  private String screen(MockHttpServletRequestBuilder request, UUID account, ResultMatcher expected)
      throws Exception {
    String html =
        mvc.perform(request.with(oidcLogin().idToken(t -> t.subject(account.toString()))))
            .andExpect(expected)
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html).doesNotContainPattern("<[^>]+ style=");
    return html;
  }

  private MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request, UUID account) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  private List<String> activityOf(UUID account) {
    return jdbc.queryForList(
        "select category from account_activity where account_id = ? order by category",
        String.class,
        account);
  }

  @Test
  void onlySuccessfulChangesCountAsActivityOncePerDayAndCategory() throws Exception {
    UUID person = accountOfAge(0);
    screen(get("/app/home"), person, status().isOk());
    assertThat(activityOf(person)).as("mirar no es actividad").isEmpty();

    mvc.perform(
            api(put("/api/v1/me/professional-profile"), person)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Ana\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            api(put("/api/v1/me/professional-profile"), person)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"\",\"version\":1}"))
        .andExpect(status().isBadRequest());
    screen(post("/app/account/recruiter").with(csrf()), person, status().is3xxRedirection());
    screen(post("/app/account/recruiter").with(csrf()), person, status().is3xxRedirection());
    screen(post("/app/notices/read").with(csrf()), person, status().is3xxRedirection());

    assertThat(activityOf(person)).containsExactly("ACCOUNT", "PROFILE");
  }

  @Test
  void theSurveyIsOfferedAnsweredOnceAndUnlinkedWhenTheAccountIsAnonymized() throws Exception {
    UUID fresh = accountOfAge(1);
    assertThat(screen(get("/app/home"), fresh, status().isOk()))
        .doesNotContain("¿Nos das tu opinión?");
    assertThat(screen(get("/app/survey"), fresh, status().isOk())).contains("Todavía es pronto");

    UUID person = accountOfAge(20);
    assertThat(screen(get("/app/home"), person, status().isOk())).contains("¿Nos das tu opinión?");
    assertThat(screen(get("/app/survey"), person, status().isOk()))
        .contains("usaría este sistema", "name=\"q10\"", "name=\"nps\"", "name=\"_csrf\"");
    assertThat(
            screen(
                post("/app/survey").with(csrf()).param("q1", "5"),
                person,
                status().isUnprocessableContent()))
        .contains("Responde todas las preguntas.");

    var answer = post("/app/survey").with(csrf()).param("nps", "10");
    for (int i = 1; i <= 10; i++) {
      answer.param("q" + i, i % 2 == 1 ? "5" : "1");
    }
    screen(answer, person, status().is3xxRedirection());

    assertThat(screen(get("/app/survey"), person, status().isOk())).contains("ya contestaste");
    assertThat(screen(get("/app/home"), person, status().isOk()))
        .doesNotContain("¿Nos das tu opinión?");
    assertThat(
            jdbc.queryForObject(
                "select sus_score from survey_responses where account_id = ?",
                Double.class,
                person))
        .isEqualTo(100);

    long before = jdbc.queryForObject("select count(*) from survey_responses", Long.class);
    unlink.execute(new UnlinkSurveyResponsesCommand(new AccountId(person)));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from survey_responses where account_id = ?", Long.class, person))
        .isZero();
    assertThat(jdbc.queryForObject("select count(*) from survey_responses", Long.class))
        .isEqualTo(before);
  }

  @Test
  void aDismissedInvitationDisappears() throws Exception {
    UUID person = accountOfAge(30);

    screen(post("/app/survey/dismiss").with(csrf()), person, status().is3xxRedirection());

    assertThat(screen(get("/app/home"), person, status().isOk()))
        .doesNotContain("¿Nos das tu opinión?");
    assertThat(screen(get("/app/survey"), person, status().isOk())).contains("name=\"nps\"");
    assertThat(activityOf(person)).isEmpty();
  }

  @Test
  void onlyAnOperatorSeesTheMetricsAndAdoptionUsesTheLastWeekOfTheFirstMonth() throws Exception {
    UUID active = accountOfAge(40);
    UUID gone = accountOfAge(40);
    // Registrados hace 40 días: su día 24 fue hace 16 y su día 30, hace 10.
    jdbc.update(
        "insert into account_activity values (?, (now() at time zone 'utc')::date - 12, 'CV')",
        active);
    jdbc.update(
        "insert into account_activity values (?, (now() at time zone 'utc')::date - 39, 'CV')",
        gone);

    assertThat(screen(get("/app/operator/metrics"), OPERATOR, status().isOk()))
        .contains("Adopción a 30 días", "Usabilidad (SUS)", "Satisfacción (NPS)", "Reclutadores");
    assertThat(screen(get("/app/home"), OPERATOR, status().isOk()))
        .contains("/app/operator/metrics")
        .doesNotContain("¿Nos das tu opinión?");
    mvc.perform(api(get("/api/v1/admin/product-metrics"), OPERATOR))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.all.adoption.n").isNumber())
        .andExpect(jsonPath("$.all.adoption.hits").isNumber())
        .andExpect(jsonPath("$.candidates.sus.n").isNumber());
    assertThat(screen(get("/app/operator/metrics"), active, status().isNotFound()))
        .contains("No encontramos esa página");
    mvc.perform(api(get("/api/v1/admin/product-metrics"), gone)).andExpect(status().isNotFound());
  }
}
