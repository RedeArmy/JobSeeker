package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** REQ-C-05 contra las cadenas reales: lo propio sale completo y lo ajeno no sale. */
class DataExportIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String CANDIDATE_NAME = "Exportada Candidata";
  private static final String RECRUITER_NAME = "Reclutador Ajeno";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  private MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request, UUID account) {
    String token =
        KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
    return request.header("Authorization", "Bearer " + token);
  }

  private String send(MockHttpServletRequestBuilder request, UUID account, String body)
      throws Exception {
    return mvc.perform(api(request, account).contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().is2xxSuccessful())
        .andReturn()
        .getResponse()
        .getContentAsString();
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

  private record Story(UUID candidate, UUID recruiter, String job, String application) {}

  // Una candidata postula a la vacante de un reclutador, que la descarta con un motivo interno.
  private Story story() throws Exception {
    UUID recruiter = account(false, true);
    send(
        put("/api/v1/me/professional-profile"),
        recruiter,
        "{\"fullName\":\"" + RECRUITER_NAME + "\",\"version\":0}");
    String job =
        JsonPath.read(
            send(
                post("/api/v1/job/postings"),
                recruiter,
                "{\"title\":\"Exportable\",\"description\":\"Java\",\"version\":0}"),
            "$.id");
    send(
        put("/api/v1/job/postings/" + job + "/requirements"),
        recruiter,
        "{\"requirements\":[{\"type\":\"SKILL\",\"skillName\":\"Java\",\"mandatory\":true}],"
            + "\"version\":1}");
    send(
        post("/api/v1/job/postings/" + job + "/transitions"),
        recruiter,
        "{\"to\":\"PUBLISHED\",\"version\":2}");
    UUID candidate = account(true, false);
    send(
        put("/api/v1/me/professional-profile"),
        candidate,
        "{\"fullName\":\"" + CANDIDATE_NAME + "\",\"headline\":\"Backend\",\"version\":0}");
    send(
        put("/api/v1/me/candidate-profile"),
        candidate,
        "{\"contactEmail\":\"exportada@example.test\",\"version\":0}");
    jdbc.update(
        "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
            + " file_type, size_bytes, sha256, is_current, uploaded_at)"
            + " select ?, id, ?, 'mi-cv.pdf', 'PDF', 10, repeat('a', 64), true, now()"
            + " from candidate_profiles where account_id = ?",
        UUID.randomUUID(),
        "cv/" + UUID.randomUUID(),
        candidate);
    String application =
        JsonPath.read(
            send(post("/api/v1/ats/jobs/" + job + "/applications"), candidate, "{}"), "$.id");
    jdbc.update(
        "update applications set status = 'REJECTED', rejection_reason = 'NOT_A_FIT'"
            + " where id = ?::uuid",
        application);
    return new Story(candidate, recruiter, job, application);
  }

  private static Map<String, String> unzip(byte[] bytes) throws IOException {
    Map<String, String> entries = new LinkedHashMap<>();
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
      }
    }
    return entries;
  }

  private String dataOf(MockHttpServletRequestBuilder request) throws Exception {
    byte[] zip =
        mvc.perform(request)
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(
                header()
                    .string(
                        "Content-Disposition", "attachment; filename=\"mis-datos-jobseeker.zip\""))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    return unzip(zip).get("datos.json");
  }

  private static JsonNode sections(String data) {
    return JsonMapper.builder().build().readTree(data).path("sections");
  }

  @Test
  void aCandidateGetsTheirOwnDataAndNothingOfTheRecruiterNorTheInternalReason() throws Exception {
    Story story = story();

    String data = dataOf(api(get("/api/v1/me/export"), story.candidate()));

    assertThat(data)
        .contains(CANDIDATE_NAME, "exportada@example.test", "mi-cv.pdf", story.application())
        .doesNotContain(
            RECRUITER_NAME,
            story.recruiter().toString(),
            "NOT_A_FIT",
            "rejection_reason",
            "object_key");
    JsonNode sections = sections(data);
    assertThat(sections.path("applications").get(0).path("status").asString())
        .isEqualTo("REJECTED");
    assertThat(sections.path("jobPostings").size()).isZero();
    assertThat(sections.path("account").get(0).path("id").asString())
        .isEqualTo(story.candidate().toString());
    // El almacén de pruebas no responde: el archivo queda anotado y el resto se entrega igual.
    assertThat(data).contains("\"filesNotAvailable\": [\"cv/1-mi-cv.pdf\"]");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from audit_log where actor_account_id = ?"
                    + " and action = 'ACCOUNT_DATA_EXPORTED'",
                Long.class,
                story.candidate()))
        .isOne();
  }

  @Test
  void aRecruiterGetsTheirPostingsAndNothingAboutTheApplicants() throws Exception {
    Story story = story();

    String data =
        dataOf(
            post("/app/account/export")
                .with(oidcLogin().idToken(t -> t.subject(story.recruiter().toString())))
                .with(csrf()));

    assertThat(data)
        .contains(RECRUITER_NAME, "Exportable")
        .doesNotContain(
            CANDIDATE_NAME,
            "exportada@example.test",
            story.candidate().toString(),
            story.application());
    assertThat(sections(data).path("jobPostings").get(0).path("requirements").size()).isOne();
    assertThat(sections(data).path("applications").size()).isZero();
  }

  @Test
  void theScreenExplainsWhatIsIncludedAndDownloadingNeedsTheToken() throws Exception {
    UUID person = account(true, false);
    var session = oidcLogin().idToken(t -> t.subject(person.toString()));

    assertThat(
            mvc.perform(get("/app/account/export").with(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString())
        .contains("datos.json", "name=\"_csrf\"");
    mvc.perform(post("/app/account/export").with(session)).andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/me/export")).andExpect(status().isUnauthorized());
  }

  /**
   * Cada tabla de la base está decidida: o sale en la exportación, en las secciones que se nombran,
   * o se excluye con su motivo. Una tabla nueva rompe esta prueba.
   */
  @Test
  void everyTableIsEitherExportedOrExcludedForAReason() throws Exception {
    Map<String, List<String>> exported =
        Map.ofEntries(
            Map.entry("accounts", List.of("account")),
            Map.entry("legal_acceptances", List.of("legalAcceptances")),
            Map.entry("company_memberships", List.of("companyMemberships")),
            Map.entry("companies", List.of("companyMemberships")),
            Map.entry("recruiter_backups", List.of("backups")),
            Map.entry("account_notices", List.of("notices")),
            Map.entry("account_contacts", List.of("contact")),
            Map.entry("notification_preferences", List.of("notificationPreferences")),
            Map.entry("notification_deliveries", List.of("notificationDeliveries")),
            Map.entry("account_activity", List.of("activity")),
            Map.entry("recruiter_verifications", List.of("recruiterVerification")),
            Map.entry("recruiter_endorsements", List.of("recruiterEndorsements")),
            Map.entry("survey_responses", List.of("surveyResponses")),
            Map.entry("survey_dismissals", List.of("surveyDismissals")),
            Map.entry("abuse_reports", List.of("abuseReportsMade")),
            Map.entry("professional_profiles", List.of("professionalProfile")),
            Map.entry("experiences", List.of("experiences")),
            Map.entry("education_entries", List.of("education")),
            Map.entry("certifications", List.of("certifications")),
            Map.entry("projects", List.of("projects")),
            Map.entry("candidate_profiles", List.of("candidateProfile")),
            Map.entry("recruiter_profiles", List.of("recruiterProfile")),
            Map.entry("recruiter_templates", List.of("recruiterTemplates")),
            Map.entry("branded_cv_exports", List.of("brandedCvExports")),
            Map.entry("candidate_skills", List.of("skills")),
            Map.entry("candidate_languages", List.of("languages")),
            Map.entry("candidate_work_authorizations", List.of("workAuthorizations")),
            Map.entry("candidate_availability_exclusions", List.of("availabilityExclusions")),
            Map.entry("candidate_company_exclusions", List.of("companyExclusions")),
            Map.entry("recruiter_candidate_exclusions", List.of("candidateExclusions")),
            Map.entry("candidate_cv_files", List.of("cvFiles")),
            Map.entry("job_postings", List.of("jobPostings")),
            Map.entry("job_requirements", List.of("jobPostings")),
            Map.entry("job_posting_transfers", List.of("jobPostingTransfers")),
            Map.entry("eligibility_rules", List.of("jobPostings")),
            Map.entry("application_questions", List.of("jobPostings")),
            Map.entry("saved_questions", List.of("savedQuestions")),
            Map.entry("saved_job_searches", List.of("savedSearches")),
            Map.entry("candidate_invitations", List.of("eligibilityInvitations")),
            Map.entry("applications", List.of("applications")),
            Map.entry("application_status_history", List.of("applications")),
            Map.entry("application_profile_snapshots", List.of("applications")),
            Map.entry("recontact_invitations", List.of("invitations")),
            Map.entry("application_follow_up_requests", List.of("followUps")),
            Map.entry("application_follow_up_items", List.of("followUps")),
            Map.entry("application_answers", List.of("answers")),
            Map.entry("answer_files", List.of("answerFiles")),
            Map.entry("saved_candidates", List.of("savedCandidates")),
            Map.entry("experience_proposals", List.of("experienceProposals")),
            Map.entry("compatibility_scores_current", List.of("compatibilityScores")),
            Map.entry("compatibility_score_snapshots", List.of("compatibilityScoreHistory")),
            Map.entry("profile_view_log", List.of("shownInSuggestions", "suggestionsISaw")),
            Map.entry("audit_log", List.of("auditedActions")),
            Map.entry("feature_flag_accounts", List.of("featurePilots")),
            Map.entry("match_feedback", List.of("matchFeedbackGiven")));
    Map<String, String> excluded =
        Map.ofEntries(
            Map.entry("outbox_events", "mensajería interna, solo identificadores"),
            Map.entry("processed_events", "deduplicación técnica"),
            Map.entry("idempotency_keys", "caché técnica de 24 horas"),
            Map.entry("matching_work_queue", "cola de trabajo"),
            Map.entry("profile_embeddings", "números derivados del texto que ya se exporta"),
            Map.entry(
                "experience_embeddings",
                "números derivados de las experiencias que ya se exportan"),
            Map.entry("job_embeddings", "números derivados de la vacante"),
            Map.entry(
                "profile_embedding_accounts", "correspondencia interna entre identificadores"),
            Map.entry("flyway_schema_history", "historial del esquema"),
            Map.entry(
                "candidate_profile_moderation",
                "decisión de la plataforma sobre un perfil, no un dato de la persona (BR-MOD-04)"),
            Map.entry(
                "pipeline_substages",
                "etiquetas del reclutador sobre su vacante; el candidato nunca las ve (BR-TRACK-03)"),
            Map.entry(
                "stage_messages",
                "mensajes del reclutador por columna de su vacante; son de la vacante, no de una persona"),
            Map.entry(
                "application_notes",
                "notas internas del reclutador sobre la postulación; el candidato no las ve (REQ-R-02)"),
            Map.entry(
                "application_substages",
                "etiqueta interna del reclutador sobre una postulación (BR-TRACK-03)"),
            Map.entry(
                "job_posting_scheduled_transitions",
                "programaciones de una vacante del reclutador, sin datos de una persona; la vacante ya se exporta"),
            Map.entry(
                "company_aliases",
                "nombres de una empresa que aprueba un operador, sin datos de una persona"),
            Map.entry(
                "company_email_domains",
                "dominios de una empresa que aprueba un operador, sin datos de una persona"),
            Map.entry(
                "recruiter_email_challenges",
                "desafíos transitorios de 24 horas; al terminar la dirección se borra y no queda dato personal"),
            Map.entry("feature_flags", "configuración de la plataforma, sin datos de nadie"),
            Map.entry("scheduled_job_leases", "arrendamientos de trabajos, sin datos de nadie"),
            Map.entry(
                "standard_questions",
                "bolsa de la plataforma; la auditoría guarda quién la cambió"),
            Map.entry("skills", "taxonomía de referencia (ESCO y locales), sin datos de nadie"),
            Map.entry("skill_labels", "etiquetas de la taxonomía de referencia"),
            Map.entry("skill_link_blocklist", "claves que la taxonomía nunca enlaza"),
            Map.entry("skill_taxonomy_imports", "registro de importaciones de la taxonomía"));

    Set<String> tables =
        new TreeSet<>(
            jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'"
                    + " and table_type = 'BASE TABLE'",
                String.class));
    assertThat(tables)
        .as("tablas sin decidir")
        // Sin tablas, `allSatisfy` pasaría sin comprobar nada.
        .isNotEmpty()
        .allSatisfy(
            t -> assertThat(exported.containsKey(t) || excluded.containsKey(t)).as(t).isTrue());

    UUID person = account(true, false);
    JsonNode sections = sections(dataOf(api(get("/api/v1/me/export"), person)));
    exported
        .values()
        .forEach(names -> names.forEach(n -> assertThat(sections.has(n)).as(n).isTrue()));
  }
}
