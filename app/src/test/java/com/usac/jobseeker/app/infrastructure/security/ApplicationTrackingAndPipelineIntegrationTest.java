package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataCommand;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataUseCase;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Sub-pasos 3 y 4 del TDD de `ats` de punta a punta: retirar y repostular, el tracker del candidato
 * (también con la vacante eliminada), y el pipeline y el detalle del reclutador, con la API real,
 * Postgres y los seis módulos. Lo que los dobles no pueden: la autorización cruzada entre módulos,
 * que el candidato nunca vea el motivo de un descarte y la anonimización vista desde el pipeline.
 */
class ApplicationTrackingAndPipelineIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final String TRACKER = "/api/v1/tracker/applications";
  private static final String APPLICATIONS = "/api/v1/ats/applications/";
  private static final String ERROR_CODE = "$.error.code";
  private static final String NAME = "Ana Ejemplo";
  private static final String EMAIL = "ana.ejemplo@example.test";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AnonymizeProfileDataUseCase anonymize;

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

  private String published(UUID owner, String title) throws Exception {
    MvcResult created =
        mvc.perform(
                json(
                    post(POSTINGS),
                    owner,
                    "{\"title\":\"" + title + "\",\"description\":\"Java\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn();
    String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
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
    return id;
  }

  private UUID candidate() throws Exception {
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
    return id;
  }

  private String apply(UUID candidate, String job) throws Exception {
    MvcResult result =
        mvc.perform(authed(post("/api/v1/ats/jobs/" + job + "/applications"), candidate))
            .andExpect(status().isCreated())
            .andReturn();
    return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
  }

  private void rejectInTheDatabase(String application, String reason) {
    jdbc.update(
        "update applications set status = 'REJECTED', rejection_reason = ?, version = version + 1"
            + " where id = ?::uuid",
        reason,
        application);
  }

  // ---- sub-paso 3: retirar y el tracker ----

  @Test
  void aCandidateWithdrawsSeesItInTheTrackerAndCanApplyAgain() throws Exception {
    String job = published(account(false, true), "Backend Java");
    UUID candidate = candidate();
    String first = apply(candidate, job);

    mvc.perform(authed(post(APPLICATIONS + first + "/withdrawal"), candidate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WITHDRAWN"))
        .andExpect(jsonPath("$.history.length()").value(2))
        .andExpect(jsonPath("$.history[1].by").value("CANDIDATE"));
    mvc.perform(authed(post(APPLICATIONS + first + "/withdrawal"), candidate))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("INVALID_TRANSITION"));
    String second = apply(candidate, job);

    mvc.perform(authed(get(TRACKER), candidate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(20))
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.content[0].id").value(second))
        .andExpect(jsonPath("$.content[0].job.title").value("Backend Java"))
        .andExpect(jsonPath("$.content[0].job.status").value("PUBLISHED"))
        .andExpect(jsonPath("$.content[1].status").value("WITHDRAWN"));
    // TD-080: la segunda página sigue a la primera, y un tamaño fuera de rango se rechaza.
    mvc.perform(authed(get(TRACKER + "?page=1&size=1"), candidate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].status").value("WITHDRAWN"));
    mvc.perform(authed(get(TRACKER + "?size=101"), candidate))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_CODE).value("VALIDATION_FAILED"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where event_type ="
                    + " 'ats.application_status_changed' and aggregate_id = ?::uuid",
                Integer.class,
                first))
        .isEqualTo(1);
  }

  // Regla 2: la postulación de otro candidato no existe, ni para retirarla ni para verla.
  @Test
  void anotherCandidatesApplicationDoesNotExist() throws Exception {
    String job = published(account(false, true), "Backend");
    String theirs = apply(candidate(), job);
    UUID me = candidate();

    mvc.perform(authed(post(APPLICATIONS + theirs + "/withdrawal"), me))
        .andExpect(status().isNotFound());
    mvc.perform(authed(get(TRACKER + "/" + theirs), me)).andExpect(status().isNotFound());
    mvc.perform(authed(get(TRACKER), account(false, true)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath(ERROR_CODE).value("FORBIDDEN_CAPABILITY"));
  }

  // BR-TRACK-03 y BR-JOB-09: el candidato ve el descarte sin su motivo, y su postulación sigue
  // en el tracker aunque la vacante se elimine; para el reclutador, ese pipeline ya no existe.
  @Test
  void theCandidateNeverSeesTheReasonAndKeepsADeletedPostingInTheTracker() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    rejectInTheDatabase(application, "CANDIDATE_UNRESPONSIVE");
    jdbc.update(
        "update job_postings set status = 'DELETED', deleted_at = now() where id = ?::uuid", job);

    String body =
        mvc.perform(authed(get(TRACKER + "/" + application), candidate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REJECTED"))
            .andExpect(jsonPath("$.job.status").value("DELETED"))
            .andExpect(jsonPath("$.job.title").value("Backend"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(body).doesNotContain("CANDIDATE_UNRESPONSIVE");
    mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/applications"), recruiter))
        .andExpect(status().isNotFound());
  }

  // ---- sub-paso 4: el pipeline y el detalle ----

  @Test
  void theOwnerSeesThePipelineAndTheDetailWithContactAndReasons() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    String application = apply(candidate(), job);
    rejectInTheDatabase(application, "NOT_A_FIT");

    mvc.perform(
            authed(get("/api/v1/ats/jobs/" + job + "/applications?sort=date&size=5"), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.truncated").value(false))
        .andExpect(jsonPath("$.content[0].id").value(application))
        .andExpect(jsonPath("$.content[0].candidate.fullName").value(NAME))
        .andExpect(jsonPath("$.content[0].candidate.contactEmail").doesNotExist())
        .andExpect(jsonPath("$.content[0].rejectionReason").value("NOT_A_FIT"))
        // Sin Ollama en las pruebas no hay vector: el puntaje está pendiente, nunca a medias.
        .andExpect(jsonPath("$.content[0].score.status").value("PENDING"))
        .andExpect(jsonPath("$.content[0].score.overall").doesNotExist());
    mvc.perform(authed(get(APPLICATIONS + application), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidate.contactEmail").value(EMAIL))
        .andExpect(jsonPath("$.rejectionReason").value("NOT_A_FIT"))
        .andExpect(jsonPath("$.history[0].toStatus").value("ACTIVE"));
    mvc.perform(
            authed(
                get("/api/v1/ats/jobs/" + job + "/applications?status=REJECTED&minScore=10"),
                recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
  }

  // Regla 1: otro reclutador no ve ni el pipeline ni el detalle, ni el contacto.
  @Test
  void anotherRecruiterSeesNothing() throws Exception {
    String job = published(account(false, true), "Backend");
    String application = apply(candidate(), job);
    UUID other = account(false, true);

    mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/applications"), other))
        .andExpect(status().isNotFound());
    mvc.perform(authed(get(APPLICATIONS + application), other)).andExpect(status().isNotFound());
    mvc.perform(authed(get(APPLICATIONS + application), account(true, false)))
        .andExpect(status().isForbidden());
  }

  @Test
  void anUnknownFilterValueIsAValidationError() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");

    mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/applications?status=LOST"), recruiter))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_CODE).value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.error.details[0].field").value("status"));
    mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/applications?size=500"), recruiter))
        .andExpect(status().isBadRequest());
  }

  // BR-DATA-05: tras anonimizar, la postulación sigue en el pipeline con el marcador y sin
  // contacto.
  @Test
  void anAnonymizedCandidateStaysInThePipelineAsThePlaceholder() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    UUID candidate = candidate();
    String application = apply(candidate, job);

    anonymize.execute(new AnonymizeProfileDataCommand(new AccountId(candidate)));

    String body =
        mvc.perform(authed(get(APPLICATIONS + application), recruiter))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.candidate.fullName").value("Candidato eliminado"))
            .andExpect(jsonPath("$.candidate.anonymized").value(true))
            .andExpect(jsonPath("$.candidate.contactEmail").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(body).doesNotContain(NAME).doesNotContain(EMAIL);
  }

  // ---- sub-paso 5: los movimientos del reclutador ----

  private MockHttpServletRequestBuilder move(UUID recruiter, String path, String body) {
    return json(path.startsWith("PUT ") ? put(path.substring(4)) : post(path), recruiter, body);
  }

  // ---- ADR-0022 sub-paso 4: los cambios llegan al candidato como aviso (tdd/notifications.md §12)
  // ----

  private long updateNotices(UUID candidate) {
    return jdbc.queryForObject(
        "select count(*) from account_notices where account_id = ?"
            + " and notice_type = 'APPLICATION_UPDATED'",
        Long.class,
        candidate);
  }

  private long handledStatusChanges(String application) {
    return jdbc.queryForObject(
        "select count(*) from processed_events p join outbox_events o on o.id = p.event_id"
            + " where p.consumer = 'ats-application-update-notice' and o.aggregate_id = ?::uuid",
        Long.class,
        application);
  }

  // La bandeja la vacía el sondeador real de este contexto: se espera a que atienda los eventos.
  private void awaitHandled(String application, long events) {
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(() -> assertThat(handledStatusChanges(application)).isEqualTo(events));
  }

  private void pilotFor(UUID candidate) throws Exception {
    String operator =
        "Bearer "
            + KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(OPERATOR.toString()).build();
    String flag = "/api/v1/admin/feature-flags/application-update-notices";
    mvc.perform(
            put(flag)
                .header("Authorization", operator)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(put(flag + "/accounts/" + candidate).header("Authorization", operator))
        .andExpect(status().isNoContent());
  }

  @Test
  void eachRecruiterMoveNotifiesThePilotCandidateButNotTheirOwnWithdrawal() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Notificaciones");
    UUID candidate = candidate();
    pilotFor(candidate);
    String application = apply(candidate, job);
    String base = APPLICATIONS + application;

    mvc.perform(
            move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"INTERVIEW\",\"version\":1}"))
        .andExpect(status().isOk());
    awaitHandled(application, 1);
    assertThat(updateNotices(candidate)).isOne();

    mvc.perform(authed(post(APPLICATIONS + application + "/withdrawal"), candidate))
        .andExpect(status().isOk());
    awaitHandled(application, 2);
    assertThat(updateNotices(candidate)).as("su propio retiro no se le avisa").isOne();
  }

  // TD-061: movimientos seguidos con el aviso sin leer dejan un solo aviso, y por tanto un correo.
  @Test
  void consecutiveMovesAreGroupedWhileTheNoticeIsUnread() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Agrupados");
    UUID candidate = candidate();
    pilotFor(candidate);
    String application = apply(candidate, job);
    String base = APPLICATIONS + application;

    mvc.perform(move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"REVIEW\",\"version\":1}"))
        .andExpect(status().isOk());
    mvc.perform(
            move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"INTERVIEW\",\"version\":2}"))
        .andExpect(status().isOk());
    awaitHandled(application, 2);
    assertThat(updateNotices(candidate)).isOne();

    jdbc.update("update account_notices set read_at = now() where account_id = ?", candidate);
    mvc.perform(move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"OFFER\",\"version\":3}"))
        .andExpect(status().isOk());
    awaitHandled(application, 3);
    assertThat(updateNotices(candidate)).isEqualTo(2);
  }

  @Test
  void aCandidateOutsideThePilotGetsNoNotice() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Sin piloto");
    UUID candidate = candidate();
    String application = apply(candidate, job);

    mvc.perform(
            move(
                recruiter,
                "PUT " + APPLICATIONS + application + "/stage",
                "{\"stage\":\"INTERVIEW\",\"version\":1}"))
        .andExpect(status().isOk());
    awaitHandled(application, 1);

    assertThat(updateNotices(candidate)).isZero();
  }

  // ---- REQ-R-01 y BR-TRACK-03: estados internos del reclutador ----

  // Lo que el candidato no puede ver: una etiqueta puesta por el reclutador dentro de la columna.
  @Test
  void aRecruiterLabelsAnApplicationAndTheCandidateNeverSeesIt() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Con etiquetas");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    String substages = "/api/v1/ats/jobs/" + job + "/substages";

    MvcResult created =
        mvc.perform(
                json(
                    post(substages),
                    recruiter,
                    "{\"stage\":\"OFFER\",\"name\":\"Pendiente de aprobar sueldo\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$[0].name").value("Pendiente de aprobar sueldo"))
            .andReturn();
    String substage = JsonPath.read(created.getResponse().getContentAsString(), "$[0].id");
    mvc.perform(
            move(
                recruiter,
                "PUT " + APPLICATIONS + application + "/stage",
                "{\"stage\":\"OFFER\",\"version\":1,\"substageId\":\"" + substage + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stage").value("OFFER"));

    mvc.perform(authed(get(substages), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assignments[0].applicationId").value(application))
        .andExpect(jsonPath("$.assignments[0].substageId").value(substage));
    String seen =
        mvc.perform(authed(get(TRACKER), candidate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].stage").value("OFFER"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(seen).doesNotContain("Pendiente de aprobar sueldo").doesNotContain(substage);
  }

  @Test
  void substagesBelongToTheirJobAndNobodyElseTouchesThem() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Propias");
    String substages = "/api/v1/ats/jobs/" + job + "/substages";
    String body = "{\"stage\":\"REVIEW\",\"name\":\"Filtro\"}";
    mvc.perform(json(post(substages), recruiter, body)).andExpect(status().isCreated());

    mvc.perform(json(post(substages), recruiter, body.replace("Filtro", "FILTRO")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("ALREADY_EXISTS"));
    mvc.perform(json(post(substages), recruiter, "{\"stage\":\"FINAL\",\"name\":\"x\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(authed(get(substages), account(false, true))).andExpect(status().isNotFound());
    mvc.perform(authed(get(substages), candidate())).andExpect(status().isForbidden());
    mvc.perform(get(substages)).andExpect(status().isUnauthorized());
  }

  // ---- REQ-R-06: mensaje del reclutador por columna ----

  @Test
  void theCandidateSeesTheMessageOfTheirColumnInsideTheAppAndNeverByEmail() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Con mensajes");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    String messages = "/api/v1/ats/jobs/" + job + "/stage-messages";
    String mine = TRACKER + "/" + application + "/stage-message";

    mvc.perform(
            json(
                put(messages + "/INTERVIEW"),
                recruiter,
                "{\"body\":\"Prepárate para la prueba técnica\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.INTERVIEW").value("Prepárate para la prueba técnica"));
    mvc.perform(json(put(messages + "/NEW"), recruiter, "{\"body\":\"Recibimos tu postulación\"}"))
        .andExpect(status().isOk());

    mvc.perform(authed(get(mine), candidate))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Recibimos tu postulación"));
    mvc.perform(
            move(
                recruiter,
                "PUT " + APPLICATIONS + application + "/stage",
                "{\"stage\":\"INTERVIEW\",\"version\":1}"))
        .andExpect(status().isOk());
    mvc.perform(authed(get(mine), candidate))
        .andExpect(jsonPath("$.message").value("Prepárate para la prueba técnica"));

    // Otro candidato no ve nada de esta postulación; y quien no es reclutador no gestiona.
    mvc.perform(authed(get(mine), candidate()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").doesNotExist());
    mvc.perform(authed(get(messages), candidate)).andExpect(status().isForbidden());
    mvc.perform(authed(get(messages), account(false, true))).andExpect(status().isNotFound());
    mvc.perform(json(put(messages + "/NEW"), recruiter, "{\"body\":\"  \"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(authed(delete(messages + "/NEW"), recruiter)).andExpect(status().isOk());

    // ADR-0022: el correo no lleva texto libre; el texto no está en ningún aviso.
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where payload::text like '%prueba técnica%'",
                Long.class))
        .isZero();
  }

  // ---- REQ-R-05: acciones en lote ----

  private void bulkPilotFor(UUID recruiter) throws Exception {
    String flag = "/api/v1/admin/feature-flags/bulk-application-actions";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(flag + "/accounts/" + recruiter), OPERATOR))
        .andExpect(status().isNoContent());
  }

  @Test
  void aBulkMoveReportsEachApplicationAndAFailureDoesNotUndoTheOthers() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Lote");
    String first = apply(candidate(), job);
    String second = apply(candidate(), job);
    String third = apply(candidate(), job);
    String bulk = "/api/v1/ats/jobs/" + job + "/applications/bulk";
    String body =
        "{\"action\":\"MOVE\",\"stage\":\"INTERVIEW\",\"items\":["
            + "{\"applicationId\":\""
            + first
            + "\",\"version\":1},"
            + "{\"applicationId\":\""
            + second
            + "\",\"version\":9},"
            + "{\"applicationId\":\""
            + third
            + "\",\"version\":1}]}";

    // Bandera apagada: el lote no existe para nadie.
    mvc.perform(json(post(bulk), recruiter, body)).andExpect(status().isNotFound());
    bulkPilotFor(recruiter);

    mvc.perform(json(post(bulk), recruiter, body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].result").value("OK"))
        .andExpect(jsonPath("$[1].result").value("STALE_STATE"))
        .andExpect(jsonPath("$[2].result").value("OK"));
    assertThat(stageOf(first)).isEqualTo("INTERVIEW");
    assertThat(stageOf(second)).as("la de la versión vieja no se mueve").isEqualTo("NEW");
    assertThat(stageOf(third)).isEqualTo("INTERVIEW");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where event_type ="
                    + " 'ats.application_status_changed' and aggregate_id in (?::uuid, ?::uuid)",
                Long.class,
                first,
                third))
        .as("un evento por cada una movida: las dos que se movieron")
        .isEqualTo(2);
  }

  @Test
  void aBulkRejectNeedsAReasonAndNeverTouchesAnotherRecruitersJob() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Lote 2");
    String application = apply(candidate(), job);
    bulkPilotFor(recruiter);
    String bulk = "/api/v1/ats/jobs/" + job + "/applications/bulk";
    String item = "{\"applicationId\":\"" + application + "\",\"version\":1}";

    mvc.perform(json(post(bulk), recruiter, "{\"action\":\"REJECT\",\"items\":[" + item + "]}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            json(
                post(bulk),
                recruiter,
                "{\"action\":\"REJECT\",\"reason\":\"POSITION_FILLED\",\"items\":[]}"))
        .andExpect(status().isBadRequest());
    UUID stranger = account(false, true);
    bulkPilotFor(stranger);
    mvc.perform(
            json(
                post(bulk),
                stranger,
                "{\"action\":\"MOVE\",\"stage\":\"OFFER\",\"items\":[" + item + "]}"))
        .andExpect(status().isNotFound());
    mvc.perform(
            json(
                post(bulk),
                recruiter,
                "{\"action\":\"REJECT\",\"reason\":\"POSITION_FILLED\",\"items\":[" + item + "]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].result").value("OK"));
    assertThat(
            jdbc.queryForObject(
                "select status from applications where id = ?::uuid", String.class, application))
        .isEqualTo("REJECTED");
  }

  private String stageOf(String application) {
    return jdbc.queryForObject(
        "select stage from applications where id = ?::uuid", String.class, application);
  }

  // ---- REQ-R-02: notas internas del reclutador ----

  @Test
  void aRecruiterNoteIsNeverSeenByTheCandidateAndIsEmptiedWhenTheyAreAnonymized() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Con notas");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    String notes = APPLICATIONS + application + "/notes";

    MvcResult added =
        mvc.perform(json(post(notes), recruiter, "{\"body\":\"Pidió trabajar remoto\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$[0].mine").value(true))
            .andReturn();
    String note = JsonPath.read(added.getResponse().getContentAsString(), "$[0].id");
    mvc.perform(json(put(notes + "/" + note), recruiter, "{\"body\":\"Pidió remoto 4 días\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].body").value("Pidió remoto 4 días"));

    String seen =
        mvc.perform(authed(get(TRACKER), candidate))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(seen).doesNotContain("remoto");
    mvc.perform(authed(get(notes), candidate)).andExpect(status().isForbidden());
    mvc.perform(authed(get(notes), account(false, true))).andExpect(status().isNotFound());
    mvc.perform(json(post(notes), recruiter, "{\"body\":\"  \"}"))
        .andExpect(status().isBadRequest());

    anonymize.execute(new AnonymizeProfileDataCommand(new AccountId(candidate)));
    awaitErased(application);
    mvc.perform(authed(get(notes), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].erased").value(true))
        .andExpect(jsonPath("$[0].body").value(""));
  }

  // El borrado va por la bandeja: se espera a que el consumidor lo procese.
  private void awaitErased(String application) {
    await()
        .atMost(Duration.ofSeconds(20))
        .untilAsserted(
            () ->
                assertThat(
                        jdbc.queryForObject(
                            "select count(*) from application_notes where application_id ="
                                + " ?::uuid and erased_at is null",
                            Long.class,
                            application))
                    .as("la nota se vacía por la bandeja")
                    .isZero());
  }

  // ---- BR-VIS-12 y 13: la solicitud de contacto a un sugerido (REQ-C-07) ----

  // Lo que `matching` habría guardado al mostrarle el perfil como sugerido: el registro de lo
  // visto, la copia de `discoverable` y la relación cuenta-perfil.
  private UUID shownAsSuggested(UUID recruiter, String job, UUID candidate) {
    UUID profile =
        jdbc.queryForObject(
            "select id from candidate_profiles where account_id = ?", UUID.class, candidate);
    jdbc.update(
        "insert into profile_embeddings (candidate_profile_id, discoverable) values (?, true)"
            + " on conflict (candidate_profile_id) do update set discoverable = true",
        profile);
    jdbc.update(
        "insert into profile_embedding_accounts (account_id, candidate_profile_id) values (?, ?)"
            + " on conflict (account_id) do nothing",
        candidate,
        profile);
    jdbc.update(
        "insert into profile_view_log (id, viewer_account_id, candidate_profile_id,"
            + " job_posting_id, context) values (?, ?, ?, ?::uuid, 'SUGGESTION')",
        UUID.randomUUID(),
        recruiter,
        profile,
        job);
    return profile;
  }

  @Test
  void aVerifiedRecruiterRequestsContactAndTheCandidateAcceptsByApplying() throws Exception {
    UUID recruiter = account(false, true);
    jdbc.update("update accounts set recruiter_verification = 'VERIFIED' where id = ?", recruiter);
    String job = published(recruiter, "Contacto");
    UUID candidate = candidate();
    UUID profile = shownAsSuggested(recruiter, job, candidate);
    String requests = "/api/v1/ats/jobs/" + job + "/contact-requests";
    String body = "{\"candidateProfileId\":\"" + profile + "\"}";

    mvc.perform(json(post(requests), recruiter, body)).andExpect(status().isCreated());
    mvc.perform(json(post(requests), recruiter, body))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("INVALID_STATE"));

    String invitations =
        mvc.perform(authed(get("/api/v1/tracker/invitations"), candidate))
            .andExpect(jsonPath("$[0].origin").value("SUGGESTION"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String invitation = JsonPath.read(invitations, "$[0].invitationId");
    mvc.perform(
            authed(post("/api/v1/tracker/invitations/" + invitation + "/acceptance"), candidate))
        .andExpect(status().isCreated());

    assertThat(
            jdbc.queryForObject(
                "select count(*) from applications where candidate_account_id = ?"
                    + " and job_posting_id = ?::uuid",
                Integer.class,
                candidate,
                job))
        .isOne();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from account_notices where account_id = ?"
                    + " and notice_type = 'CONTACT_REQUEST'",
                Integer.class,
                candidate))
        .isOne();
  }

  @Test
  void contactNeedsAVerifiedRecruiterAndAProfileThatWasShownToThem() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Sin verificar");
    UUID candidate = candidate();
    UUID profile = shownAsSuggested(account(false, true), job, candidate);
    String requests = "/api/v1/ats/jobs/" + job + "/contact-requests";
    String body = "{\"candidateProfileId\":\"" + profile + "\"}";

    mvc.perform(json(post(requests), recruiter, body)).andExpect(status().isForbidden());
    jdbc.update("update accounts set recruiter_verification = 'VERIFIED' where id = ?", recruiter);
    // Se le mostró a otro reclutador, no a este: no se confirma que exista.
    mvc.perform(json(post(requests), recruiter, body)).andExpect(status().isNotFound());
    mvc.perform(json(post(requests), recruiter, "{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("candidateProfileId"));
  }

  // ---- BR-MATCH-11: valorar un puntaje (REQ-R-13) ----

  private void storedScore(UUID profile, String job, double overall) {
    jdbc.update(
        "insert into compatibility_scores_current (candidate_profile_id, job_posting_id, overall,"
            + " completeness, calibrated, algorithm_version, breakdown, reason)"
            + " values (?, ?::uuid, ?, 1, false, '1|modelo|aaaaaaaa|bbbbbbbb', '{}'::jsonb, 'SUGGESTED')"
            + " on conflict (candidate_profile_id, job_posting_id) do update set overall ="
            + " excluded.overall",
        profile,
        job,
        overall);
  }

  @Test
  void bothSidesRateTheScoreAndTheOperatorSeesTheirDisagreementFirst() throws Exception {
    UUID recruiter = account(false, true);
    jdbc.update("update accounts set recruiter_verification = 'VERIFIED' where id = ?", recruiter);
    String job = published(recruiter, "Valoración");
    UUID candidate = candidate();
    UUID profile = shownAsSuggested(recruiter, job, candidate);
    storedScore(profile, job, 82);

    mvc.perform(
            json(
                put("/api/v1/matching/jobs/" + job + "/suggestions/" + profile + "/feedback"),
                recruiter,
                "{\"verdict\":\"NOT_USEFUL\",\"reason\":\"EXPERIENCE\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(
            json(
                put("/api/v1/matching/jobs/" + job + "/score/feedback"),
                candidate,
                "{\"verdict\":\"USEFUL\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(
            json(
                put("/api/v1/matching/jobs/" + job + "/score/feedback"),
                candidate,
                "{\"verdict\":\"NOT_USEFUL\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("reason"));

    String listed =
        mvc.perform(authed(get("/api/v1/admin/matching/feedback?limit=500"), OPERATOR))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> ofThisPair =
        JsonPath.read(listed, "$[?(@.candidateProfileId == '" + profile + "')].disagreement");
    assertThat(ofThisPair).containsOnly("SIDES_DISAGREE").hasSize(2);
    assertThat(listed).doesNotContain(candidate.toString(), recruiter.toString());
    mvc.perform(authed(get("/api/v1/admin/matching/feedback"), recruiter))
        .andExpect(status().isNotFound());
  }

  @Test
  void aRecruiterCannotRateAProfileThatWasNotShownToThem() throws Exception {
    UUID recruiter = account(false, true);
    jdbc.update("update accounts set recruiter_verification = 'VERIFIED' where id = ?", recruiter);
    String job = published(recruiter, "No mostrado");
    UUID candidate = candidate();
    UUID profile = shownAsSuggested(account(false, true), job, candidate);
    storedScore(profile, job, 50);

    mvc.perform(
            json(
                put("/api/v1/matching/jobs/" + job + "/suggestions/" + profile + "/feedback"),
                recruiter,
                "{\"verdict\":\"USEFUL\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void theRecruiterMovesRejectsAndReopensAndTheCandidateSeesItWithoutTheReason() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    String base = APPLICATIONS + application;

    mvc.perform(
            move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"INTERVIEW\",\"version\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stage").value("INTERVIEW"))
        .andExpect(jsonPath("$.version").value(2));
    mvc.perform(move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"OFFER\",\"version\":1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("STALE_STATE"));
    mvc.perform(move(recruiter, base + "/decision", "{\"decision\":\"REJECTED\",\"version\":2}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("reason"));
    mvc.perform(
            move(
                recruiter,
                base + "/decision",
                "{\"decision\":\"REJECTED\",\"reason\":\"CANDIDATE_UNRESPONSIVE\",\"version\":2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.rejectionReason").value("CANDIDATE_UNRESPONSIVE"));

    String seen =
        mvc.perform(authed(get(TRACKER + "/" + application), candidate))
            .andExpect(jsonPath("$.status").value("REJECTED"))
            .andExpect(jsonPath("$.stage").value("INTERVIEW"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(seen).doesNotContain("CANDIDATE_UNRESPONSIVE");

    // D3: vuelve a la columna que tenía, y el motivo queda solo en el historial del reclutador.
    mvc.perform(move(recruiter, base + "/reopening", "{\"version\":3}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.stage").value("INTERVIEW"))
        .andExpect(jsonPath("$.rejectionReason").doesNotExist())
        .andExpect(jsonPath("$.history[2].rejectionReason").value("CANDIDATE_UNRESPONSIVE"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where event_type ="
                    + " 'ats.application_status_changed' and aggregate_id = ?::uuid",
                Integer.class,
                application))
        .isEqualTo(3);
  }

  @Test
  void aHireIsFinalAndAnotherRecruiterCannotMoveAnything() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    String application = apply(candidate(), job);
    String base = APPLICATIONS + application;

    mvc.perform(
            move(
                account(false, true), base + "/decision", "{\"decision\":\"HIRED\",\"version\":1}"))
        .andExpect(status().isNotFound());
    mvc.perform(move(recruiter, base + "/decision", "{\"decision\":\"HIRED\",\"version\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("HIRED"));
    mvc.perform(move(recruiter, base + "/reopening", "{\"version\":2}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("INVALID_TRANSITION"));
    mvc.perform(move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"OFFER\",\"version\":2}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("INVALID_TRANSITION"));
  }

  // BR-TRACK-04: con la vacante archivada, un descarte ya no se reabre.
  @Test
  void aRejectionOnAnArchivedPostingCannotBeReopened() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Backend");
    String application = apply(candidate(), job);
    String base = APPLICATIONS + application;
    mvc.perform(
            move(
                recruiter,
                base + "/decision",
                "{\"decision\":\"REJECTED\",\"reason\":\"NOT_A_FIT\",\"version\":1}"))
        .andExpect(status().isOk());
    jdbc.update(
        "update job_postings set status = 'ARCHIVED', closed_at = now(), archived_at = now()"
            + " where id = ?::uuid",
        job);

    mvc.perform(move(recruiter, base + "/reopening", "{\"version\":2}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_CODE).value("INVALID_STATE"));
  }

  // ---- REQ-P-04: lo sensible deja rastro, sin datos personales ----

  private java.util.List<String> actionsOf(UUID actor) {
    return jdbc.queryForList(
        "select action from audit_log where actor_account_id = ? order by at, action",
        String.class,
        actor);
  }

  @Test
  void seeingCandidatesMovingThemAndDeletingTheAccountAreAudited() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter, "Auditada");
    UUID candidate = candidate();
    String application = apply(candidate, job);
    String base = APPLICATIONS + application;

    mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/applications"), recruiter))
        .andExpect(status().isOk());
    mvc.perform(authed(get(base), recruiter)).andExpect(status().isOk());
    mvc.perform(
            move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"INTERVIEW\",\"version\":1}"))
        .andExpect(status().isOk());
    // Un movimiento rechazado no deja rastro: no ocurrió nada.
    mvc.perform(move(recruiter, "PUT " + base + "/stage", "{\"stage\":\"OFFER\",\"version\":1}"))
        .andExpect(status().isConflict());
    mvc.perform(
            json(
                post(POSTINGS + "/" + job + "/transitions"),
                recruiter,
                "{\"to\":\"CLOSED\",\"version\":3}"))
        .andExpect(status().isOk());
    mvc.perform(authed(post(base + "/withdrawal"), candidate)).andExpect(status().isOk());
    mvc.perform(authed(post("/api/v1/me/deletion-request"), candidate))
        .andExpect(status().is2xxSuccessful());

    assertThat(actionsOf(recruiter))
        .containsExactly(
            "JOB_POSTING_STATUS_CHANGED",
            "APPLICANTS_LISTED",
            "APPLICATION_VIEWED",
            "APPLICATION_STATUS_CHANGED",
            // La respuesta al movimiento devuelve el detalle: es otra vista de sus datos.
            "APPLICATION_VIEWED",
            "JOB_POSTING_STATUS_CHANGED");
    assertThat(actionsOf(candidate))
        .containsExactly("APPLICATION_WITHDRAWN", "ACCOUNT_DELETION_REQUESTED");
    // BR-DATA-01: el rastro lleva identificadores y códigos, nunca nombres ni correos.
    assertThat(
            jdbc.queryForList(
                "select coalesce(details::text, '') from audit_log where actor_account_id in (?, ?)",
                String.class,
                recruiter,
                candidate))
        .isNotEmpty()
        .allSatisfy(d -> assertThat(d).doesNotContain(NAME, EMAIL, "@"));
  }
}
