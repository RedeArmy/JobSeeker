package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsUseCase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * BR-JOB-12 a 20 y 29 de punta a punta: la bandera, la API del dueño, la ejecución real contra
 * Postgres cuando la fecha llega y el aviso cuando una se omite. Lo que los dobles no pueden: la
 * tabla con sus restricciones, el `SKIP LOCKED` y las cadenas de seguridad.
 */
class ScheduledTransitionsIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String FLAG = "/api/v1/admin/feature-flags/scheduled-transitions";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ExecuteScheduledJobPostingTransitionsUseCase execute;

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

  private UUID recruiter() {
    UUID id = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_recruiter_enabled) values (?, true)", id);
    return id;
  }

  private void pilotFor(UUID account) throws Exception {
    mvc.perform(json(put(FLAG), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(FLAG + "/accounts/" + account), OPERATOR))
        .andExpect(status().isNoContent());
  }

  /** Un borrador con la habilidad mínima, listo para publicarse. */
  private String draft(UUID owner) throws Exception {
    String id =
        JsonPath.read(
            mvc.perform(
                    json(
                        post("/api/v1/job/postings"),
                        owner,
                        "{\"title\":\"Programada\",\"description\":\"Java\",\"version\":0}"))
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
    return id;
  }

  private static String path(String posting) {
    return "/api/v1/job/postings/" + posting + "/scheduled-transitions";
  }

  private static String body(String from, String to, Instant at) {
    return "{\"from\":\"" + from + "\",\"to\":\"" + to + "\",\"scheduledAt\":\"" + at + "\"}";
  }

  private String statusOf(String posting) {
    return jdbc.queryForObject(
        "select status from job_postings where id = ?::uuid", String.class, posting);
  }

  private void makeDue(String schedule) {
    jdbc.update(
        "update job_posting_scheduled_transitions set scheduled_at = now() - interval '1 minute'"
            + " where id = ?::uuid",
        schedule);
  }

  @Test
  void theFeatureDoesNotExistUntilTheFlagIsOnAndItIsOnlyTheOwners() throws Exception {
    UUID owner = recruiter();
    String posting = draft(owner);
    Instant at = Instant.now().plusSeconds(3600);

    mvc.perform(json(post(path(posting)), owner, body("DRAFT", "PUBLISHED", at)))
        .andExpect(status().isNotFound());
    pilotFor(owner);

    mvc.perform(json(post(path(posting)), owner, body("DRAFT", "PUBLISHED", at)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.state").value("PENDING"));
    UUID stranger = recruiter();
    pilotFor(stranger);
    mvc.perform(authed(get(path(posting)), stranger)).andExpect(status().isNotFound());
    mvc.perform(authed(get(path(posting)), owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
    // Un par fuera del catálogo y una fecha pasada se rechazan sin guardar nada.
    mvc.perform(json(post(path(posting)), owner, body("CLOSED", "ARCHIVED", at)))
        .andExpect(status().isBadRequest());
    mvc.perform(json(post(path(posting)), owner, body("DRAFT", "PUBLISHED", Instant.now())))
        .andExpect(status().isBadRequest());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from job_posting_scheduled_transitions where job_posting_id ="
                    + " ?::uuid",
                Long.class,
                posting))
        .isEqualTo(1L);
  }

  // BR-JOB-19 y 12: publicar y cerrar por adelantado; cada paso al llegar su fecha.
  @Test
  void aChainRunsWhenItsDatesArriveAndWritesTheSameEventsAsTheManualPath() throws Exception {
    UUID owner = recruiter();
    pilotFor(owner);
    String posting = draft(owner);
    Instant soon = Instant.now().plusSeconds(3600);
    String publish =
        JsonPath.read(
            mvc.perform(json(post(path(posting)), owner, body("DRAFT", "PUBLISHED", soon)))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    String close =
        JsonPath.read(
            mvc.perform(
                    json(
                        post(path(posting)),
                        owner,
                        body("PUBLISHED", "CLOSED", soon.plusSeconds(7200))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    // BR-JOB-20: cerrar antes de publicar rompe la cadena.
    mvc.perform(
            json(post(path(posting)), owner, body("PUBLISHED", "CLOSED", soon.minusSeconds(1800))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].code").value("CHAIN_ORDER"));

    makeDue(publish);
    execute.execute();

    assertThat(statusOf(posting)).isEqualTo("PUBLISHED");
    assertThat(
            jdbc.queryForObject(
                "select state from job_posting_scheduled_transitions where id = ?::uuid",
                String.class,
                publish))
        .isEqualTo("EXECUTED");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where aggregate_id = ?::uuid and event_type ="
                    + " 'job.posting_published'",
                Long.class,
                posting))
        .isEqualTo(1L);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from audit_log where action = 'JOB_POSTING_STATUS_CHANGED' and"
                    + " target_id = ?::uuid",
                Long.class,
                posting))
        .isEqualTo(1L);
    // El cierre sigue pendiente hasta su fecha.
    assertThat(
            jdbc.queryForObject(
                "select count(*) from job_posting_scheduled_transitions where job_posting_id ="
                    + " ?::uuid and state = 'PENDING'",
                Long.class,
                posting))
        .isEqualTo(1L);
    assertThat(close).isNotBlank();
  }

  // BR-JOB-16 y 17: cambiarla a mano antes anula lo programado; si no, se omite y se avisa.
  @Test
  void aManualChangeCancelsTheSameDestinationAndAChangedStateIsSkippedWithANotice()
      throws Exception {
    UUID owner = recruiter();
    pilotFor(owner);
    String posting = draft(owner);
    Instant at = Instant.now().plusSeconds(3600);
    String publish =
        JsonPath.read(
            mvc.perform(json(post(path(posting)), owner, body("DRAFT", "PUBLISHED", at)))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");

    mvc.perform(
            json(
                post("/api/v1/job/postings/" + posting + "/transitions"),
                owner,
                "{\"to\":\"PUBLISHED\",\"version\":2}"))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select state from job_posting_scheduled_transitions where id = ?::uuid",
                String.class,
                publish))
        .isEqualTo("CANCELLED");

    // Cerrar a las 10 y reabrir a mano antes: el cierre programado sigue esperando `PUBLISHED`.
    String close =
        JsonPath.read(
            mvc.perform(json(post(path(posting)), owner, body("PUBLISHED", "CLOSED", at)))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + posting + "/transitions"),
                owner,
                "{\"to\":\"CLOSED\",\"version\":3}"))
        .andExpect(status().isOk());
    // Cerrada a mano, lo programado hacia `CLOSED` ya se canceló; se programa la reapertura y se
    // vuelve a cerrar la vacante por otro lado para que su origen deje de coincidir.
    String reopen =
        JsonPath.read(
            mvc.perform(json(post(path(posting)), owner, body("CLOSED", "PUBLISHED", at)))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    jdbc.update("update job_postings set status = 'ARCHIVED' where id = ?::uuid", posting);
    makeDue(reopen);

    execute.execute();

    assertThat(
            jdbc.queryForObject(
                "select skip_reason from job_posting_scheduled_transitions where id = ?::uuid",
                String.class,
                reopen))
        .isEqualTo("STATE_CHANGED");
    assertThat(statusOf(posting)).isEqualTo("ARCHIVED");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from account_notices where account_id = ? and notice_type ="
                    + " 'SCHEDULED_TRANSITION_SKIPPED'",
                Long.class,
                owner))
        .isEqualTo(1L);
    assertThat(close).isNotBlank();
  }

  // BR-JOB-18: cancelar cuando se quiera, una sola vez.
  @Test
  void aPendingScheduleIsCancelledOnceAndNeverRunsAfterwards() throws Exception {
    UUID owner = recruiter();
    pilotFor(owner);
    String posting = draft(owner);
    String schedule =
        JsonPath.read(
            mvc.perform(
                    json(
                        post(path(posting)),
                        owner,
                        body("DRAFT", "PUBLISHED", Instant.now().plusSeconds(3600))))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");

    mvc.perform(authed(delete(path(posting) + "/" + schedule), owner))
        .andExpect(status().isNoContent());
    mvc.perform(authed(delete(path(posting) + "/" + schedule), owner))
        .andExpect(status().isNotFound());
    makeDue(schedule);
    execute.execute();

    assertThat(statusOf(posting)).isEqualTo("DRAFT");
  }
}
