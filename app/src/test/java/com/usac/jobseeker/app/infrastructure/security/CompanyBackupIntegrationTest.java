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
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionUseCase;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.OwnerAccountEventsConsumer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Empresa y reclutador de respaldo de punta a punta (ADR-0024, BR-ACCT-12 a 17, BR-JOB-24 y 25): un
 * operador aprueba, el colega acepta, el pipeline pasa al pedir la eliminación y vuelve al
 * cancelar, y pasa al salir de la empresa; quien pierde su respaldo recibe el aviso.
 */
class CompanyBackupIntegrationTest extends SharedIssuerIntegrationTest {

  private static final Pattern INLINE_STYLE = Pattern.compile("<[^>]+ style=");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private CancelAccountDeletionUseCase cancel;
  @Autowired private OwnerAccountEventsConsumer jobConsumer;

  private final String company = "Acme " + UUID.randomUUID();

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

  private UUID member() throws Exception {
    UUID id = account(false, true);
    mvc.perform(json(post("/api/v1/me/company"), id, "{\"companyName\":\"" + company + "\"}"))
        .andExpect(status().isAccepted());
    mvc.perform(api(post("/api/v1/admin/company-memberships/" + id + "/approval"), OPERATOR))
        .andExpect(status().isNoContent());
    mvc.perform(
            json(
                put("/api/v1/admin/recruiters/" + id + "/verification"),
                OPERATOR,
                "{\"status\":\"VERIFIED\"}"))
        .andExpect(status().isOk());
    return id;
  }

  private void backup(UUID owner, UUID by) throws Exception {
    mvc.perform(json(put("/api/v1/me/backup"), owner, "{\"backupAccountId\":\"" + by + "\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(api(post("/api/v1/me/backup-requests/" + owner + "/acceptance"), by))
        .andExpect(status().isNoContent());
  }

  private String published(UUID owner) throws Exception {
    String created =
        mvc.perform(
                json(
                    post("/api/v1/job/postings"),
                    owner,
                    "{\"title\":\"Backend Respaldo\",\"description\":\"Java\",\"version\":0}"))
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
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + id + "/transitions"),
                owner,
                "{\"to\":\"PUBLISHED\",\"version\":2}"))
        .andExpect(status().isOk());
    return id;
  }

  private String applicationTo(String job) throws Exception {
    UUID candidate = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                candidate,
                "{\"fullName\":\"Ana Candidata\",\"headline\":\"Backend\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                candidate,
                "{\"contactEmail\":\"ana.respaldo@example.test\",\"version\":0}"))
        .andExpect(status().isCreated());
    jdbc.update(
        "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
            + " file_type, size_bytes, sha256, is_current, uploaded_at)"
            + " select ?, id, ?, 'cv.pdf', 'PDF', 10, repeat('a', 64), true, now()"
            + " from candidate_profiles where account_id = ?",
        UUID.randomUUID(),
        "cv/" + UUID.randomUUID(),
        candidate);
    return JsonPath.read(
        mvc.perform(api(post("/api/v1/ats/jobs/" + job + "/applications"), candidate))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.id");
  }

  // Entrega a `job` los eventos de la cuenta como lo haría la bandeja (quizá ya lo hizo: es
  // idempotente). El sondeo real corre en este contexto y puede entregar el mismo evento a la vez:
  // la escritura que pierde la carrera falla con StaleState y, como hace la bandeja (ADR-0016), se
  // reintenta y encuentra el trabajo hecho.
  private void deliver(UUID account, String type) {
    List<OutboxEvent> events =
        jdbc.query(
            "select id, payload::text, aggregate_version from outbox_events where event_type = ?"
                + " and aggregate_id = ? order by aggregate_version",
            (row, n) ->
                new OutboxEvent(
                    row.getObject(1, UUID.class),
                    "account",
                    account,
                    row.getLong(3),
                    type,
                    1,
                    row.getString(2),
                    null),
            type,
            account);
    for (OutboxEvent event : events) {
      consumeRetrying(event);
    }
  }

  private void consumeRetrying(OutboxEvent event) {
    for (int attempt = 1; ; attempt++) {
      try {
        jobConsumer.consume(event);
        return;
      } catch (StaleStateException raced) {
        if (attempt == 3) {
          throw raced;
        }
      }
    }
  }

  private UUID ownerOf(String job) {
    return jdbc.queryForObject(
        "select recruiter_account_id from job_postings where id = ?::uuid", UUID.class, job);
  }

  private static OidcLoginRequestPostProcessor as(UUID subject) {
    return oidcLogin().idToken(token -> token.subject(subject.toString()));
  }

  @Test
  void thePipelineMovesToTheBackupWhileDeletionIsPendingAndComesBackIfCancelled() throws Exception {
    UUID ana = member();
    UUID beto = member();
    backup(ana, beto);
    String job = published(ana);
    String application = applicationTo(job);

    mvc.perform(api(post("/api/v1/me/deletion-request"), ana)).andExpect(status().isAccepted());
    deliver(ana, "account.deletion_requested");

    assertThat(ownerOf(job)).isEqualTo(beto);
    mvc.perform(api(get("/api/v1/ats/applications/" + application), beto))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidate.fullName").value("Ana Candidata"));
    mvc.perform(api(get("/api/v1/me/notices"), beto))
        .andExpect(jsonPath("$[0].type").value("POSTINGS_RECEIVED"));

    assertThat(cancel.execute(new CancelAccountDeletionCommand(new AccountId(ana)))).isTrue();
    deliver(ana, "account.deletion_cancelled");

    assertThat(ownerOf(job)).isEqualTo(ana);
    mvc.perform(api(get("/api/v1/ats/applications/" + application), beto))
        .andExpect(status().isNotFound());
  }

  @Test
  void leavingTheCompanyMovesThePostingsAndWarnsThoseWhoLoseTheirBackup() throws Exception {
    UUID ana = member();
    UUID beto = member();
    UUID carla = member();
    backup(ana, beto);
    backup(carla, ana);
    String job = published(ana);

    mvc.perform(api(delete("/api/v1/me/company"), ana)).andExpect(status().isNoContent());
    deliver(ana, "company.member_left");

    assertThat(ownerOf(job)).isEqualTo(beto);
    mvc.perform(api(get("/api/v1/job/postings").param("scope", "MINE"), ana))
        .andExpect(jsonPath("$.totalElements").value(0));
    // BR-ACCT-15 y 16: Carla tenía a Ana de respaldo; se retira sola y se le avisa.
    mvc.perform(api(get("/api/v1/me/company"), carla))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.backupAccountId").doesNotExist());
    mvc.perform(api(get("/api/v1/me/notices"), carla))
        .andExpect(jsonPath("$[0].type").value("BACKUP_REMOVED"));
    String home =
        mvc.perform(get("/app/home").with(as(carla)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(home).contains("Te quedaste sin reclutador de respaldo");
    mvc.perform(post("/app/notices/read").with(as(carla)).with(csrf()))
        .andExpect(status().isFound());
  }

  // TD-053, BR-JOB-26: sin respaldo, quien se va pierde los procesos en el mismo instante (antes de
  // que ningún evento se entregue), y las publicadas se cierran.
  @Test
  void withoutABackupTheLeaverLosesTheProcessesAtOnceAndPublishedOnesAreClosed() throws Exception {
    UUID ana = member();
    String job = published(ana);
    String application = applicationTo(job);
    mvc.perform(api(get("/api/v1/ats/applications/" + application), ana))
        .andExpect(status().isOk());

    mvc.perform(api(post("/api/v1/admin/company-memberships/" + ana + "/removal"), OPERATOR))
        .andExpect(status().isNoContent());

    mvc.perform(api(get("/api/v1/ats/applications/" + application), ana))
        .andExpect(status().isNotFound());
    mvc.perform(api(get("/api/v1/ats/jobs/" + job + "/applications"), ana))
        .andExpect(status().isNotFound());
    mvc.perform(api(get("/api/v1/job/postings").param("scope", "MINE"), ana))
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + job + "/transitions"),
                ana,
                "{\"to\":\"CLOSED\",\"version\":3}"))
        .andExpect(status().isNotFound());
    mvc.perform(get("/app/jobs/" + job + "/pipeline").with(as(ana)))
        .andExpect(status().isNotFound());
    deliver(ana, "company.member_left");

    assertThat(
            jdbc.queryForObject(
                "select status from job_postings where id = ?::uuid", String.class, job))
        .isEqualTo("CLOSED");
  }

  @Test
  void theScreenShowsTheColleaguesAndTheOperatorChannelIsHiddenFromOthers() throws Exception {
    UUID ana = member();
    UUID beto = member();
    String page =
        mvc.perform(get("/app/company").with(as(ana)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(page)
        .contains(company, "No tienes respaldo configurado", beto.toString())
        .contains("Reclutador " + beto.toString().substring(0, 8))
        .doesNotContainPattern(INLINE_STYLE);
    mvc.perform(
            post("/app/company/backup")
                .with(as(ana))
                .with(csrf())
                .param("backupAccountId", beto.toString()))
        .andExpect(status().isFound());
    mvc.perform(api(get("/api/v1/me/company"), beto))
        .andExpect(jsonPath("$.backupRequests[0]").value(ana.toString()));
    mvc.perform(api(get("/api/v1/admin/company-memberships"), ana))
        .andExpect(status().isNotFound());
    mvc.perform(get("/app/company").with(as(account(true, false))))
        .andExpect(status().isForbidden());
  }

  // TD-055, BR-JOB-27: sin respaldo, un operador pasa la vacante huérfana a otro de la empresa.
  @Test
  void theOperatorGivesAnOrphanedPostingToAnotherMemberOfTheCompany() throws Exception {
    UUID ana = member();
    UUID beto = member();
    String job = published(ana);
    String application = applicationTo(job);
    mvc.perform(api(delete("/api/v1/me/company"), ana)).andExpect(status().isNoContent());
    deliver(ana, "company.member_left");

    mvc.perform(api(get("/api/v1/admin/orphaned-postings"), OPERATOR))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.jobPostingId=='" + job + "')].status").value("CLOSED"));
    mvc.perform(
            json(
                post("/api/v1/admin/orphaned-postings/" + job + "/assignment"),
                OPERATOR,
                "{\"accountId\":\"" + account(false, true) + "\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            json(
                post("/api/v1/admin/orphaned-postings/" + job + "/assignment"),
                OPERATOR,
                "{\"accountId\":\"" + beto + "\"}"))
        .andExpect(status().isNoContent());

    assertThat(ownerOf(job)).isEqualTo(beto);
    mvc.perform(api(get("/api/v1/ats/applications/" + application), beto))
        .andExpect(status().isOk());
    mvc.perform(api(get("/api/v1/admin/orphaned-postings"), beto)).andExpect(status().isNotFound());
  }

  // TD-056, BR-VIS-09 a 11: desde la empresa nueva se invita a quien está abierto a trabajar; no
  // se ve nada del proceso anterior, y aceptar crea un proceso nuevo donde sí aparece su contacto.
  @Test
  void aRecruiterInvitesAPastCandidateIntoANewProcessOfTheNewCompany() throws Exception {
    UUID ana = member();
    String oldJob = published(ana);
    String oldApplication = applicationTo(oldJob);
    UUID candidate =
        jdbc.queryForObject(
            "select candidate_account_id from applications where id = ?::uuid",
            UUID.class,
            oldApplication);
    mvc.perform(api(delete("/api/v1/me/company"), ana)).andExpect(status().isNoContent());
    deliver(ana, "company.member_left");
    mvc.perform(
            json(
                post("/api/v1/me/company"),
                ana,
                "{\"companyName\":\"Nueva " + UUID.randomUUID() + "\"}"))
        .andExpect(status().isAccepted());
    mvc.perform(api(post("/api/v1/admin/company-memberships/" + ana + "/approval"), OPERATOR))
        .andExpect(status().isNoContent());
    String newJob = published(ana);

    // Sin estar abierto a trabajar no aparece (BR-VIS-11).
    mvc.perform(api(get("/api/v1/ats/past-candidates"), ana))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile/availability"),
                candidate,
                "{\"status\":\"ACTIVELY_LOOKING\",\"version\":1}"))
        .andExpect(status().isOk());
    String listed =
        mvc.perform(api(get("/api/v1/ats/past-candidates"), ana))
            .andExpect(jsonPath("$[0].fullName").value("Ana Candidata"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(listed).doesNotContain("ana.respaldo@example.test", oldApplication, oldJob);
    String screen =
        mvc.perform(get("/app/recontact").with(as(ana)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(screen)
        .contains("Ana Candidata", "Backend Respaldo")
        .doesNotContain("ana.respaldo@example.test")
        .doesNotContainPattern(INLINE_STYLE);

    mvc.perform(
            json(
                post("/api/v1/ats/invitations"),
                ana,
                "{\"candidateAccountId\":\""
                    + candidate
                    + "\",\"jobPostingId\":\""
                    + newJob
                    + "\"}"))
        .andExpect(status().isCreated());
    String invitations =
        mvc.perform(api(get("/api/v1/tracker/invitations"), candidate))
            .andExpect(jsonPath("$[0].jobPostingId").value(newJob))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String invitation = JsonPath.read(invitations, "$[0].invitationId");
    assertThat(
            mvc.perform(get("/app/invitations").with(as(candidate)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString())
        .contains("Aceptar y postular");
    String accepted =
        mvc.perform(
                api(post("/api/v1/tracker/invitations/" + invitation + "/acceptance"), candidate))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String newApplication = JsonPath.read(accepted, "$.applicationId");

    mvc.perform(api(get("/api/v1/ats/applications/" + newApplication), ana))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidate.contactEmail").value("ana.respaldo@example.test"))
        .andExpect(jsonPath("$.history.length()").value(1));
    mvc.perform(api(get("/api/v1/ats/applications/" + oldApplication), ana))
        .andExpect(status().isNotFound());
  }
}
