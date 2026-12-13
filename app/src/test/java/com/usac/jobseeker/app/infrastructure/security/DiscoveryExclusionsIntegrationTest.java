package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
