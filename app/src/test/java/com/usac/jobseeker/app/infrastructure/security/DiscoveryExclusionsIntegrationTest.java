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
import com.usac.jobseeker.ats.infrastructure.adapter.in.event.HiredExperienceConsumer;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.CompanyProcessPort;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Las exclusiones del descubrimiento de punta a punta (ADR-0035 D3, D5, D18), con `cv`, `auth` y
 * `job` reales: la vacante deja de existir para el candidato en el listado, el detalle y la
 * postulación, y solo con la bandera encendida para él.
 */
class DiscoveryExclusionsIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final String EXCLUSIONS = "/api/v1/me/candidate-profile/company-exclusions";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private CompanyProcessPort companyProcesses;
  @Autowired private HiredExperienceConsumer hired;

  @Test
  void aRecruiterExclusionACompanyExclusionAndTheEmployerHideTheirPostings() throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID candidate = candidate();
    UUID profile =
        jdbc.queryForObject(
            "select id from candidate_profiles where account_id = ?", UUID.class, candidate);
    UUID company = companyOf(recruiter);
    String name =
        jdbc.queryForObject("select name from companies where id = ?", String.class, company);

    // Con la bandera apagada el canal no existe y nada se oculta.
    mvc.perform(authed(get(EXCLUSIONS), candidate)).andExpect(status().isNotFound());
    pilot(candidate, recruiter);
    assertSees(candidate, job, true);

    String excluded = "/api/v1/me/candidate-exclusions/" + profile;
    mvc.perform(authed(put(excluded), recruiter)).andExpect(status().isNoContent());
    assertSees(candidate, job, false);
    mvc.perform(authed(post("/api/v1/ats/jobs/" + job + "/applications"), candidate))
        .andExpect(status().isNotFound());
    mvc.perform(authed(delete(excluded), recruiter)).andExpect(status().isNoContent());
    assertSees(candidate, job, true);

    String added =
        mvc.perform(json(post(EXCLUSIONS), candidate, "{\"companyName\":\"" + name + ", S.A.\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertSees(candidate, job, false);
    String id = JsonPath.read(added, "$.exclusions[0].id");
    mvc.perform(authed(delete(EXCLUSIONS + "/" + id), candidate)).andExpect(status().isOk());
    assertSees(candidate, job, true);

    // D3: declarar un puesto vigente en esa empresa las oculta, y cerrarlo las devuelve.
    mvc.perform(
            json(
                post("/api/v1/me/professional-profile/experiences"),
                candidate,
                "{\"title\":\"Dev\",\"company\":\""
                    + name
                    + "\",\"startDate\":\"2020-01-01\",\"version\":1}"))
        .andExpect(status().isCreated());
    assertSees(candidate, job, false);
    jdbc.update(
        "update experiences set end_date = date '2021-01-01' where company_id = ?", company);
    assertSees(candidate, job, true);
  }

  // ADR-0035 D11 y D12, con `ats`, `job`, `auth` y `matching` reales: el proceso de un colega y el
  // de la propia vacante dejan de permitir el contacto, solo con la bandera encendida.
  @Test
  void aColleaguesProcessAndAPastOneRestrictOnlyWithDiscovery() throws Exception {
    UUID recruiter = account(false, true);
    UUID colleague = account(false, true);
    UUID company = companyOf(recruiter);
    jdbc.update(
        "insert into company_memberships (id, account_id, company_id, requested_name, status,"
            + " requested_at, decided_at) values (?, ?, ?, 'x', 'ACTIVE', now(), now())",
        UUID.randomUUID(),
        colleague,
        company);
    String theirs = published(colleague);
    String mine = published(recruiter);
    UUID candidate = candidate();
    applied(candidate, theirs);

    assertThat(companyProcesses.inProcessWithColleagues(new AccountId(recruiter))).isEmpty();
    pilot(recruiter, colleague);
    assertThat(companyProcesses.inProcessWithColleagues(new AccountId(recruiter)))
        .containsExactly(new AccountId(candidate));
    assertThat(companyProcesses.inProcessWithColleagues(new AccountId(colleague))).isEmpty();
    assertThat(companyProcesses.alreadyApplied(new AccountId(recruiter), UUID.fromString(theirs)))
        .containsExactly(new AccountId(candidate));
    assertThat(companyProcesses.alreadyApplied(new AccountId(recruiter), UUID.fromString(mine)))
        .isEmpty();
  }

  // ADR-0035 §5 y §8 de punta a punta: guardar a quien postuló, verlo y leer el historial que la
  // empresa comparte, nunca fuera de ella.
  @Test
  void savedCandidatesAndCompanyHistoryExistOnlyWithDiscoveryAndInsideTheCompany()
      throws Exception {
    UUID recruiter = account(false, true);
    UUID colleague = account(false, true);
    UUID outsider = account(false, true);
    UUID company = companyOf(recruiter);
    jdbc.update(
        "insert into company_memberships (id, account_id, company_id, requested_name, status,"
            + " requested_at, decided_at) values (?, ?, ?, 'x', 'ACTIVE', now(), now())",
        UUID.randomUUID(),
        colleague,
        company);
    String theirs = published(colleague);
    UUID candidate = candidate();
    applied(candidate, theirs);
    String application =
        jdbc.queryForObject(
            "select id::text from applications where candidate_account_id = ?",
            String.class,
            candidate);
    jdbc.update(
        "insert into application_notes (id, application_id, author_account_id, body, created_at,"
            + " updated_at) values (?, ?::uuid, ?, 'Buena entrevista', now(), now())",
        UUID.randomUUID(),
        application,
        colleague);
    String saved = "/api/v1/ats/saved-candidates";
    String history = "/api/v1/ats/company-history?applicationId=" + application;
    String body = "{\"applicationId\":\"" + application + "\"}";

    mvc.perform(authed(get(saved), colleague)).andExpect(status().isNotFound());
    pilot(recruiter, colleague, outsider);

    String stored =
        mvc.perform(json(post(saved), colleague, body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(stored, "$.id");
    assertThat(read(saved, colleague)).contains("Ana Ejemplo").doesNotContain("ana@example.test");
    // D12: el colega comparte el historial; el de fuera no llega a él ni puede guardar.
    assertThat(read(history, recruiter))
        .contains("Ana Ejemplo", "Buena entrevista", "Exclusiones")
        .doesNotContain("ana@example.test");
    mvc.perform(authed(get(history), outsider)).andExpect(status().isNotFound());
    mvc.perform(json(post(saved), outsider, body)).andExpect(status().isNotFound());
    mvc.perform(authed(delete(saved + "/" + id), recruiter)).andExpect(status().isNotFound());
    mvc.perform(authed(delete(saved + "/" + id), colleague)).andExpect(status().isNoContent());

    // Las pantallas, con los mismos casos de uso.
    assertThat(screen("/app/company-history?applicationId=" + application, recruiter))
        .contains("Buena entrevista");
    assertThat(screen("/app/saved-candidates", colleague)).contains("Candidatos guardados");
  }

  // Las dos listas de exclusión también se manejan desde la web.
  @Test
  void bothExclusionListsHaveScreens() throws Exception {
    UUID recruiter = account(false, true);
    UUID candidate = candidate();
    String profile =
        jdbc.queryForObject(
            "select id::text from candidate_profiles where account_id = ?",
            String.class,
            candidate);
    mvc.perform(web(get("/app/excluded-candidates"), recruiter)).andExpect(status().isNotFound());
    pilot(recruiter, candidate);

    mvc.perform(
            web(post("/app/excluded-candidates"), recruiter).param("candidateProfileId", profile))
        .andExpect(status().is3xxRedirection());
    assertThat(screen("/app/excluded-candidates", recruiter))
        .contains("Ana Ejemplo", "Volver a incluir");
    mvc.perform(web(post("/app/excluded-candidates/" + profile + "/removal"), recruiter))
        .andExpect(status().is3xxRedirection());
    assertThat(screen("/app/excluded-candidates", recruiter)).contains("No has excluido a nadie");

    String visibility = "/app/candidate-visibility";
    mvc.perform(
            web(post(visibility + "/company-exclusions"), candidate)
                .param("companyName", "Acme Guatemala"))
        .andExpect(status().isOk());
    assertThat(screen(visibility, candidate)).contains("Acme Guatemala");
  }

  // ADR-0035 D13 y D42: contratar propone la experiencia, con la empresa de la vacante; entra solo
  // al confirmarla y solo se cierra el puesto que la persona da por terminado.
  @Test
  void beingHiredProposesTheExperienceAndThePersonDecides() throws Exception {
    UUID recruiter = account(false, true);
    UUID company = companyOf(recruiter);
    String name =
        jdbc.queryForObject("select name from companies where id = ?", String.class, company);
    String job = published(recruiter);
    jdbc.update("update job_postings set company_id = ? where id = ?::uuid", company, job);
    UUID candidate = candidate();
    mvc.perform(
            json(
                post("/api/v1/me/professional-profile/experiences"),
                candidate,
                "{\"company\":\"Anterior\",\"title\":\"Analista\",\"startDate\":\"2020-01-01\","
                    + "\"schedule\":\"PART_TIME\",\"relationship\":\"FOUNDER\",\"version\":1}"))
        .andExpect(status().isCreated());
    applied(candidate, job);
    String application =
        jdbc.queryForObject(
            "select id::text from applications where candidate_account_id = ?",
            String.class,
            candidate);
    pilot(candidate);

    String proposals = "/api/v1/me/experience-proposals";
    deliverStatusChange(application);
    assertThat(read(proposals, candidate)).contains("\"proposals\":[]");
    mvc.perform(
            json(
                post("/api/v1/ats/applications/" + application + "/decision"),
                recruiter,
                "{\"decision\":\"HIRED\",\"version\":1}"))
        .andExpect(status().isOk());
    deliverStatusChange(application);
    deliverStatusChange(application);

    String pending = read(proposals, candidate);
    assertThat(JsonPath.<List<String>>read(pending, "$.proposals[*].title"))
        .containsExactly("Exclusiones");
    assertThat(pending).contains(name, "Analista");
    assertThat(screen("/app/home", candidate)).contains("Tienes un empleo por confirmar");
    assertThat(screen("/app/experience-proposals", candidate))
        .contains("Añadir a mi perfil", "Analista en Anterior");
    String proposal = JsonPath.read(pending, "$.proposals[0].id");
    String previous = JsonPath.read(pending, "$.activePositions[0].id");
    mvc.perform(
            web(post("/app/experience-proposals/" + proposal + "/confirmation"), candidate)
                .param("company", name)
                .param("title", "Desarrolladora")
                .param("startDate", "2026-01-15")
                .param("schedule", "FULL_TIME")
                .param("relationship", "EMPLOYEE")
                .param("ended_" + previous, "2025-12-31"))
        .andExpect(status().is3xxRedirection());

    assertThat(
            jdbc.queryForList(
                "select e.title || ' ' || coalesce(e.end_date::text, 'actual') || ' '"
                    + " || e.schedule || ' ' || e.relationship from experiences e join"
                    + " professional_profiles p on p.id = e.professional_profile_id"
                    + " where p.account_id = ? order by e.start_date",
                String.class,
                candidate))
        .containsExactly(
            "Analista 2025-12-31 PART_TIME FOUNDER", "Desarrolladora actual FULL_TIME EMPLOYEE");
    assertThat(screen("/app/profile", candidate))
        .contains("Media jornada", "Fundador o cofundador");
    // Contestada, no vuelve aunque el evento se entregue otra vez.
    deliverStatusChange(application);
    assertThat(read(proposals, candidate)).contains("\"proposals\":[]");
    mvc.perform(authed(delete(proposals + "/" + proposal), candidate))
        .andExpect(status().isNotFound());
  }

  private void deliverStatusChange(String application) {
    hired.consume(
        new OutboxEvent(
            UUID.randomUUID(),
            "APPLICATION",
            UUID.fromString(application),
            1,
            "ats.application_status_changed",
            1,
            "{\"applicationId\":\"" + application + "\"}",
            "t"));
  }

  private MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder request, UUID account) {
    return request.with(oidcLogin().idToken(t -> t.subject(account.toString()))).with(csrf());
  }

  private String read(String path, UUID account) throws Exception {
    return mvc.perform(authed(get(path), account))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private String screen(String path, UUID account) throws Exception {
    return mvc.perform(get(path).with(oidcLogin().idToken(t -> t.subject(account.toString()))))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private void applied(UUID candidate, String job) {
    UUID profile =
        jdbc.queryForObject(
            "select id from candidate_profiles where account_id = ?", UUID.class, candidate);
    UUID cv = UUID.randomUUID();
    jdbc.update(
        "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
            + " file_type, size_bytes, sha256, is_current, uploaded_at)"
            + " values (?, ?, ?, 'cv.pdf', 'PDF', 1, ?, true, now())",
        cv,
        profile,
        "cv/" + cv,
        "0".repeat(64));
    jdbc.update(
        "insert into applications (id, candidate_profile_id, candidate_account_id, job_posting_id,"
            + " cv_file_id, status, stage, version, applied_at, updated_at)"
            + " values (?, ?, ?, ?, ?, 'ACTIVE', 'NEW', 1, now(), now())",
        UUID.randomUUID(),
        profile,
        candidate,
        UUID.fromString(job),
        cv);
  }

  private void assertSees(UUID candidate, String job, boolean sees) throws Exception {
    mvc.perform(authed(get(POSTINGS + "/" + job), candidate))
        .andExpect(sees ? status().isOk() : status().isNotFound());
    String listing =
        mvc.perform(authed(get(POSTINGS + "?size=50"), candidate))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> ids = JsonPath.read(listing, "$.content[*].id");
    assertThat(ids.contains(job)).isEqualTo(sees);
  }

  private UUID companyOf(UUID recruiter) {
    UUID company = UUID.randomUUID();
    String name = "Exclusiones " + company.toString().substring(0, 8);
    jdbc.update("insert into companies (id, name, created_at) values (?, ?, now())", company, name);
    jdbc.update(
        "insert into company_aliases (alias_key, company_id, alias, own_name, created_at)"
            + " values (?, ?, ?, true, now())",
        name.toLowerCase(java.util.Locale.ROOT),
        company,
        name);
    jdbc.update(
        "insert into company_memberships (id, account_id, company_id, requested_name, status,"
            + " requested_at, decided_at) values (?, ?, ?, ?, 'ACTIVE', now(), now())",
        UUID.randomUUID(),
        recruiter,
        company,
        name);
    return company;
  }

  private void pilot(UUID... accounts) throws Exception {
    String flag = "/api/v1/admin/feature-flags/talent-discovery-identity";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    for (UUID account : accounts) {
      mvc.perform(authed(put(flag + "/accounts/" + account), OPERATOR))
          .andExpect(status().isNoContent());
    }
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

  private UUID candidate() throws Exception {
    UUID id = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                id,
                "{\"fullName\":\"Ana Ejemplo\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\"ana@example.test\",\"version\":0}"))
        .andExpect(status().isCreated());
    return id;
  }

  private String published(UUID owner) throws Exception {
    String created =
        mvc.perform(
                json(
                    post(POSTINGS),
                    owner,
                    "{\"title\":\"Exclusiones\",\"description\":\"Java\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(created, "$.id");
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
}
