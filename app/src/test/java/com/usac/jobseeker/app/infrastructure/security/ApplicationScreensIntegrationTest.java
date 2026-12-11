package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataCommand;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataUseCase;
import java.time.Instant;
import java.util.UUID;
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
 * Las pantallas del sub-paso 6 del TDD de `ats` contra la cadena web real (ADR-0020): las del
 * candidato (sus postulaciones, el detalle y retirar) y las del reclutador (el tablero, el detalle,
 * mover, descartar, reabrir y el CV). Comprueba lo que solo se ve en el HTML: las etiquetas en
 * español, que el candidato nunca lea el motivo de un descarte, los errores como `422` con solo la
 * zona de errores y la CSP sin estilos ni scripts en línea.
 */
class ApplicationScreensIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String NAME = "Ana Pantalla";
  private static final String EMAIL = "ana.pantalla@example.test";
  private static final Pattern INLINE_STYLE = Pattern.compile("<[^>]+ style=");
  private static final Pattern INLINE_SCRIPT = Pattern.compile("<script>(?!</script>)");

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AnonymizeProfileDataUseCase anonymize;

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
                    "{\"title\":\"Backend Pantallas\",\"description\":\"Java\",\"version\":0}"))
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
    return JsonPath.read(
        mvc.perform(api(post("/api/v1/ats/jobs/" + job + "/applications"), candidate))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.id");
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

  private String submit(String path, UUID account, ResultMatcher expected, String... params)
      throws Exception {
    MockHttpServletRequestBuilder request = post(path).with(csrf());
    for (int i = 0; i < params.length; i += 2) {
      request.param(params[i], params[i + 1]);
    }
    return screen(request, account, expected);
  }

  private static void assertSafe(String html) {
    assertThat(html).doesNotContainPattern(INLINE_STYLE).doesNotContainPattern(INLINE_SCRIPT);
  }

  // ---- el candidato ----

  @Test
  void theCandidateSeesTheirApplicationsInSpanishAndCanWithdrawOnce() throws Exception {
    String job = published(account(false, true));
    UUID candidate = candidate();
    String application = apply(candidate, job);

    String list = screen(get("/app/applications"), candidate, status().isOk());
    assertThat(list).contains("Backend Pantallas", "Recibida");
    assertSafe(list);

    String detail = screen(get("/app/applications/" + application), candidate, status().isOk());
    assertThat(detail).contains("Historial", "Tú", "Retirar postulación");
    assertSafe(detail);

    String withdrawn =
        submit("/app/applications/" + application + "/withdrawal", candidate, status().isOk());
    assertThat(withdrawn).contains("Retirada", "Retiraste tu postulación").doesNotContain("<html");
    String again =
        submit(
            "/app/applications/" + application + "/withdrawal",
            candidate,
            status().isUnprocessableContent());
    assertThat(again).contains("ya no se puede retirar").doesNotContain("<form");
  }

  // BR-TRACK-03: un descarte se lee como «No continúa», sin el motivo interno.
  @Test
  void aRejectionReadsNoContinuaWithoutTheReason() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID candidate = candidate();
    String application = apply(candidate, job);
    submit(
        "/app/pipeline/applications/" + application + "/decision",
        recruiter,
        status().isOk(),
        "decision",
        "REJECTED",
        "reason",
        "CANDIDATE_UNRESPONSIVE",
        "version",
        "1");

    String detail = screen(get("/app/applications/" + application), candidate, status().isOk());

    assertThat(detail)
        .contains("No continúa")
        .doesNotContain("Dejó de responder")
        .doesNotContain("CANDIDATE_UNRESPONSIVE")
        .doesNotContain("Retirar postulación");
  }

  @Test
  void anotherCandidatesApplicationIsNotFoundAndARecruiterOnlyAccountIsForbidden()
      throws Exception {
    String application = apply(candidate(), published(account(false, true)));

    assertThat(screen(get("/app/applications/" + application), candidate(), status().isNotFound()))
        .contains("No encontramos esa postulación");
    assertThat(screen(get("/app/applications"), account(false, true), status().isForbidden()))
        .contains("para candidatos");
  }

  // ---- el reclutador ----

  @Test
  void theRecruiterSeesTheBoardAndMovesRejectsAndReopensFromTheDetail() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    String application = apply(candidate(), job);
    String base = "/app/pipeline/applications/" + application;

    String board = screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk());
    assertThat(board)
        .contains("Recibida (1)", "En revisión (0)", "Entrevista (0)", "Oferta (0)")
        .contains(NAME, "Puntaje pendiente", "preliminar");
    assertSafe(board);

    String detail = screen(get(base), recruiter, status().isOk());
    assertThat(detail).contains(EMAIL, "Descargar el CV", "Mover a", "Dejó de responder");
    assertSafe(detail);

    assertThat(
            submit(
                base + "/stage", recruiter, status().isOk(), "stage", "INTERVIEW", "version", "1"))
        .contains("Movida a «Entrevista»");
    assertThat(
            submit(
                base + "/stage",
                recruiter,
                status().isUnprocessableContent(),
                "stage",
                "OFFER",
                "version",
                "1"))
        .contains("Alguien cambió esta postulación");
    assertThat(
            submit(
                base + "/decision",
                recruiter,
                status().isUnprocessableContent(),
                "decision",
                "REJECTED",
                "reason",
                "",
                "version",
                "2"))
        .contains("Elige un motivo");
    assertThat(
            submit(
                base + "/decision",
                recruiter,
                status().isOk(),
                "decision",
                "REJECTED",
                "reason",
                "NOT_A_FIT",
                "version",
                "2"))
        .contains("Descartado", "No encaja con el puesto", "Reabrir postulación");
    assertThat(submit(base + "/reopening", recruiter, status().isOk(), "version", "3"))
        .contains("Reabierta en la columna que tenía", "Entrevista");

    assertThat(screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk()))
        .contains("Entrevista (1)");
  }

  @Test
  void anotherRecruiterSeesNothingAndACandidateIsForbidden() throws Exception {
    String job = published(account(false, true));
    String application = apply(candidate(), job);

    assertThat(
            screen(
                get("/app/jobs/" + job + "/pipeline"), account(false, true), status().isNotFound()))
        .contains("No encontramos");
    assertThat(
            screen(
                get("/app/pipeline/applications/" + application),
                account(false, true),
                status().isNotFound()))
        .contains("No encontramos");
    assertThat(
            screen(
                get("/app/jobs/" + job + "/pipeline"),
                account(true, false),
                status().isForbidden()))
        .contains("para reclutadores");
  }

  // REQ-R-01 y BR-TRACK-06: el reclutador crea un estado interno desde el tablero, lo asigna desde
  // el
  // detalle y lo ve en la tarjeta; la plantilla real, el CSRF y la sesión incluidos.
  @Test
  void theRecruiterManagesInternalStatesFromTheBoardAndLabelsAnApplication() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    String application = apply(candidate(), job);
    String substages = "/app/jobs/" + job + "/substages";
    String base = "/app/pipeline/applications/" + application;

    assertThat(
            screen(
                post(substages)
                    .with(csrf())
                    .param("stage", "REVIEW")
                    .param("name", "Prueba técnica"),
                recruiter,
                status().isFound()))
        .isEmpty();
    String id =
        jdbc.queryForObject(
            "select id::text from pipeline_substages where job_posting_id = ?::uuid",
            String.class,
            job);

    assertThat(screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk()))
        .contains("Estados internos", "Prueba técnica", "Añadir estado");
    assertThat(
            submit(
                base + "/stage",
                recruiter,
                status().isOk(),
                "stage",
                "REVIEW",
                "version",
                "1",
                "substageId",
                id))
        .contains("Movida a «En revisión»");
    assertThat(screen(get(base), recruiter, status().isOk()))
        .contains("estado interno: Prueba técnica", "Guardar estado");
    String board = screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk());
    assertThat(board).contains("En revisión (1)", "Prueba técnica");
    assertSafe(board);

    // Un nombre repetido vuelve al tablero con su aviso, y lo que llega en la URL nunca se refleja.
    String back =
        screen(
            post(substages).with(csrf()).param("stage", "REVIEW").param("name", "PRUEBA TÉCNICA"),
            recruiter,
            status().isFound());
    assertThat(back).isEmpty();
    assertThat(
            screen(
                get("/app/jobs/" + job + "/pipeline?substageError=duplicate"),
                recruiter,
                status().isOk()))
        .contains("Ya existe un estado con ese nombre");
    assertThat(
            screen(
                get("/app/jobs/" + job + "/pipeline?substageError=<script>x</script>"),
                recruiter,
                status().isOk()))
        .doesNotContain("<script>x");

    screen(post(substages + "/" + id + "/delete").with(csrf()), recruiter, status().isFound());
    assertThat(screen(get(base), recruiter, status().isOk())).doesNotContain("estado interno:");
  }

  @Test
  void anotherRecruiterCannotUseTheInternalStatesOfAJobThatIsNotTheirs() throws Exception {
    String job = published(account(false, true));
    UUID stranger = account(false, true);

    screen(
        post("/app/jobs/" + job + "/substages")
            .with(csrf())
            .param("stage", "NEW")
            .param("name", "x"),
        stranger,
        status().isNotFound());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pipeline_substages where job_posting_id = ?::uuid",
                Long.class,
                job))
        .isZero();
  }

  // TD-088: elegir, confirmar y ver el resultado de cada postulación, con la bandera real.
  @Test
  void theRecruiterMovesSeveralApplicationsFromTheBoardAfterConfirmingAndSeesEachOutcome()
      throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    String first = apply(candidate(), job);
    String second = apply(candidate(), job);
    String bulk = "/app/jobs/" + job + "/bulk";

    assertThat(screen(get(bulk), recruiter, status().isOk()))
        .as("sin la bandera la sección no pinta nada")
        .doesNotContain("Acciones en lote");
    submit(bulk + "/preview", recruiter, status().isNotFound(), "action", "MOVE", "stage", "OFFER");

    String flag = "/api/v1/admin/feature-flags/bulk-application-actions";
    mvc.perform(
            api(put(flag), OPERATOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(api(put(flag + "/accounts/" + recruiter), OPERATOR))
        .andExpect(status().isNoContent());

    String form = screen(get(bulk), recruiter, status().isOk());
    assertThat(form).contains("Acciones en lote", NAME, first + ":1", second + ":1");
    assertSafe(form);
    assertThat(
            submit(
                bulk + "/preview",
                recruiter,
                status().isOk(),
                "item",
                first + ":1",
                "item",
                second + ":1",
                "action",
                "MOVE",
                "stage",
                "OFFER"))
        .contains("Confirma la acción en lote", "mover a «Oferta»", "<strong>2</strong>");
    assertThat(
            submit(
                bulk + "/preview", recruiter, status().isOk(), "action", "MOVE", "stage", "OFFER"))
        .contains("Elige entre 1 y 50");

    // La segunda lleva una versión vieja: una se mueve y la otra se explica, sin deshacer la
    // primera.
    String result =
        submit(
            bulk + "/apply",
            recruiter,
            status().isOk(),
            "item",
            first + ":1",
            "item",
            second + ":9",
            "action",
            "MOVE",
            "stage",
            "OFFER");
    assertThat(result)
        .contains("Resultado", "<strong>1</strong>", "Hecho", "Cambió mientras decidías");
    assertThat(
            jdbc.queryForObject(
                "select stage from applications where id = ?::uuid", String.class, first))
        .isEqualTo("OFFER");
    assertThat(
            jdbc.queryForObject(
                "select stage from applications where id = ?::uuid", String.class, second))
        .isEqualTo("NEW");
    assertThat(screen(get("/app/jobs/" + job + "/pipeline"), recruiter, status().isOk()))
        .contains("/bulk");
    submit(
        bulk + "/apply",
        account(false, true),
        status().isNotFound(),
        "item",
        first + ":1",
        "action",
        "MOVE",
        "stage",
        "NEW");
  }

  // REQ-R-02: la sección de notas se carga dentro del detalle, con la plantilla real y el CSRF.
  @Test
  void theRecruiterAddsEditsAndRemovesAnInternalNoteFromTheDetail() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    String application = apply(candidate(), job);
    String base = "/app/pipeline/applications/" + application;

    assertThat(screen(get(base), recruiter, status().isOk())).contains("/notes");
    assertThat(screen(get(base + "/notes"), recruiter, status().isOk()))
        .contains("Notas internas", "Todavía no hay notas", "El candidato no las ve");
    assertThat(
            submit(base + "/notes", recruiter, status().isOk(), "body", "Prefiere <b>remoto</b>"))
        .contains("Nota añadida.", "Prefiere &lt;b&gt;remoto&lt;/b&gt;")
        .doesNotContain("<b>remoto");
    String note =
        jdbc.queryForObject(
            "select id::text from application_notes where application_id = ?::uuid",
            String.class,
            application);
    assertThat(
            screen(
                put(base + "/notes/" + note).with(csrf()).param("body", "Cambió a híbrido"),
                recruiter,
                status().isOk()))
        .contains("Nota guardada.", "Cambió a híbrido");
    assertThat(submit(base + "/notes", recruiter, status().isOk(), "body", "  "))
        .contains("1 a 2 000");
    assertThat(screen(delete(base + "/notes/" + note).with(csrf()), recruiter, status().isOk()))
        .contains("Nota quitada.", "Todavía no hay notas");
    screen(get(base + "/notes"), account(false, true), status().isNotFound());
  }

  // BR-DATA-05: tras anonimizar, el detalle sigue con el marcador y el CV ya no existe (410).
  @Test
  void anAnonymizedCandidateKeepsTheApplicationButNotTheContactNorTheCv() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID candidate = candidate();
    String application = apply(candidate, job);
    anonymize.execute(new AnonymizeProfileDataCommand(new AccountId(candidate)));
    String base = "/app/pipeline/applications/" + application;

    String detail = screen(get(base), recruiter, status().isOk());
    assertThat(detail)
        .contains("Candidato eliminado", "eliminó su cuenta")
        .doesNotContain(EMAIL)
        .doesNotContain("Descargar el CV");
    assertThat(screen(get(base + "/cv"), recruiter, status().isGone()))
        .contains("El CV ya no está disponible");
  }
}
