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
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AnonymizeExpiredAccountDeletionsUseCase;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * El ciclo de eliminación de punta a punta (tdd/account-lifecycle.md, BR-DATA-02 a 06), contra la
 * cadena real, PostgreSQL y un Clavaris falso: pedir por la web y por la API, quedar suspendido,
 * cancelar, vencer el plazo, el lote que anonimiza y la cascada a Clavaris.
 */
class AccountDeletionIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String NAME = "Ana Borrable";
  private static final String EMAIL = "ana.borrable@example.test";
  private static final Pattern INLINE_STYLE = Pattern.compile("<[^>]+ style=");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private CancelAccountDeletionUseCase cancel;
  @Autowired private AnonymizeExpiredAccountDeletionsUseCase batch;
  @Autowired private EraseClavarisIdentityUseCase erase;

  @Autowired
  private com.usac.jobseeker.job.application.usecase.reassignownerpostings
          .ReassignOwnerPostingsUseCase
      reassignPostings;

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

  private String published(UUID owner) throws Exception {
    String created =
        mvc.perform(
                json(
                    post("/api/v1/job/postings"),
                    owner,
                    "{\"title\":\"Backend Borrado\",\"description\":\"Java\",\"version\":0}"))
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

  private UUID candidateWhoApplied(String job) throws Exception {
    UUID id = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                id,
                "{\"fullName\":\"" + NAME + "\",\"headline\":\"Backend\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\"" + EMAIL + "\",\"version\":0}"))
        .andExpect(status().isCreated());
    jdbc.update(
        "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
            + " file_type, size_bytes, sha256, is_current, uploaded_at)"
            + " select ?, id, ?, 'cv.pdf', 'PDF', 10, repeat('a', 64), true, now()"
            + " from candidate_profiles where account_id = ?",
        UUID.randomUUID(),
        "cv/" + UUID.randomUUID(),
        id);
    mvc.perform(api(post("/api/v1/ats/jobs/" + job + "/applications"), id))
        .andExpect(status().isCreated());
    return id;
  }

  private String deletionStatus(UUID account) {
    return jdbc.queryForObject(
        "select deletion_status from accounts where id = ?", String.class, account);
  }

  // Simula que pasó el plazo: el lote compara con el reloj real.
  private void expire(UUID account) {
    jdbc.update(
        "update accounts set scheduled_anonymization_at = now() - interval '1 second'"
            + " where id = ?",
        account);
  }

  // ---- pedir y cancelar ----

  @Test
  void theWebExplainsRecordsAndLeavesOnlyTheLogoutAndTheAccountIsSuspended() throws Exception {
    UUID id = account(true, false);

    String confirm =
        mvc.perform(
                get("/app/account/deletion")
                    .with(oidcLogin().idToken(t -> t.subject(id.toString()))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(confirm).contains("Eliminar mi cuenta", "la eliminación se cancela");
    assertThat(confirm).doesNotContainPattern(INLINE_STYLE);

    String done =
        mvc.perform(
                post("/app/account/deletion")
                    .with(oidcLogin().idToken(t -> t.subject(id.toString())))
                    .with(csrf()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(done).contains("Tu cuenta quedó suspendida", "/app/logout");
    assertThat(deletionStatus(id)).isEqualTo("PENDING_DELETION");
    mvc.perform(get("/app/home").with(oidcLogin().idToken(t -> t.subject(id.toString()))))
        .andExpect(status().isForbidden());
  }

  // BR-DATA-04: el login (aquí su caso de uso, que llama el manejador del login) lo deja todo
  // igual.
  @Test
  void theApiRequestsAndALoginWithinTheGracePeriodCancels() throws Exception {
    UUID id = account(true, false);

    mvc.perform(api(post("/api/v1/me/deletion-request"), id))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value("PENDING_DELETION"))
        .andExpect(jsonPath("$.scheduledAnonymizationAt").exists());
    mvc.perform(api(get("/api/v1/me"), id))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error.code").value("ACCOUNT_PENDING_DELETION"));

    assertThat(cancel.execute(new CancelAccountDeletionCommand(new AccountId(id)))).isTrue();

    mvc.perform(api(get("/api/v1/me"), id)).andExpect(status().isOk());
    assertThat(deletionStatus(id)).isEqualTo("ACTIVE");
  }

  // ---- el lote y la cascada ----

  @Test
  void atTheDueDateTheBatchAnonymizesKeepsTheApplicationAndErasesTheIdentity() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID candidate = candidateWhoApplied(job);
    mvc.perform(api(post("/api/v1/me/deletion-request"), candidate))
        .andExpect(status().isAccepted());

    // Antes de vencer, el lote no toca la cuenta.
    batch.execute();
    assertThat(deletionStatus(candidate)).isEqualTo("PENDING_DELETION");
    expire(candidate);
    // Vencido el plazo, entrar ya no cancela.
    assertThat(cancel.execute(new CancelAccountDeletionCommand(new AccountId(candidate))))
        .isFalse();

    batch.execute();

    assertThat(deletionStatus(candidate)).isEqualTo("ANONYMIZED");
    assertThat(
            jdbc.queryForObject(
                "select full_name from professional_profiles where account_id = ?",
                String.class,
                candidate))
        .isEqualTo("Candidato eliminado");
    // BR-DATA-05: la postulación se conserva y el reclutador la ve sin los datos del candidato.
    String application =
        jdbc.queryForObject(
            "select id::text from applications where candidate_account_id = ?",
            String.class,
            candidate);
    mvc.perform(api(get("/api/v1/ats/applications/" + application), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidate.fullName").value("Candidato eliminado"))
        .andExpect(jsonPath("$.candidate.contactEmail").doesNotExist());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where event_type = 'account.anonymized'"
                    + " and aggregate_id = ?",
                Long.class,
                candidate))
        .isOne();

    // BR-DATA-06: la cascada, como la haría la bandeja (también puede haberla hecho ya).
    erase.execute(new EraseClavarisIdentityCommand(new AccountId(candidate)));

    assertThat(ISSUER.adminRequests)
        .contains("POST /api/v1/admin/accounts/" + candidate + ":delete Bearer admin-token");
    assertThat(
            jdbc.queryForObject(
                "select identity_erased_at is not null from accounts where id = ?",
                Boolean.class,
                candidate))
        .isTrue();
  }

  // BR-JOB-23 (TD-051): al anonimizar a un reclutador sin respaldo, el sistema cierra sus vacantes
  // publicadas, que siguen visibles como cerradas.
  @Test
  void anonymizingARecruiterClosesTheirPublishedPostings() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    mvc.perform(api(post("/api/v1/me/deletion-request"), recruiter))
        .andExpect(status().isAccepted());
    // Durante la gracia la vacante sigue como estaba: el reclutador aún puede cancelar.
    assertThat(postingStatus(job)).isEqualTo("PUBLISHED");
    expire(recruiter);

    batch.execute();
    // Como lo haría la bandeja al entregar `account.anonymized` (también puede haberlo hecho ya).
    reassignPostings.execute(
        new com.usac.jobseeker.job.application.usecase.reassignownerpostings
            .ReassignOwnerPostingsCommand.Anonymized(new AccountId(recruiter)));

    assertThat(postingStatus(job)).isEqualTo("CLOSED");
    mvc.perform(api(get("/api/v1/job/postings/" + job), account(true, false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"));
  }

  private String postingStatus(String job) {
    return jdbc.queryForObject(
        "select status from job_postings where id = ?::uuid", String.class, job);
  }
}
