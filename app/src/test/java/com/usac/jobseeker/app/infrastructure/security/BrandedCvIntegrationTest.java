package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * BR-CVGEN-01 a 04 de punta a punta: las plantillas de marca de un reclutador, el CV de un
 * postulante sin contacto por omisión, el registro de cada exportación y que nadie más lo pueda
 * pedir. Lo que los dobles no pueden: la tabla real, la autorización cruzada entre `ats` y `cv` y
 * las cadenas de seguridad.
 */
class BrandedCvIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String FLAG = "/api/v1/admin/feature-flags/cv-generator";
  private static final String TEMPLATES = "/api/v1/me/recruiter-templates";
  private static final String EMAIL = "luis.gomez@example.test";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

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

  private void flag(String state) throws Exception {
    mvc.perform(json(put(FLAG), OPERATOR, "{\"state\":\"" + state + "\"}"))
        .andExpect(status().isNoContent());
  }

  private String published(UUID owner) throws Exception {
    String id =
        JsonPath.read(
            mvc.perform(
                    json(
                        post("/api/v1/job/postings"),
                        owner,
                        "{\"title\":\"Con CV de marca\",\"description\":\"Java\",\"version\":0}"))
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
                "{\"fullName\":\"Luis Gómez\",\"headline\":\"Analista\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\""
                    + EMAIL
                    + "\",\"contactPhone\":\"+502 5555 1234\","
                    + "\"version\":0}"))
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
        mvc.perform(authed(post("/api/v1/ats/jobs/" + job + "/applications"), candidate))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.id");
  }

  private String template(UUID recruiter, String name) throws Exception {
    String body =
        mvc.perform(
                json(
                    post(TEMPLATES),
                    recruiter,
                    "{\"name\":\""
                        + name
                        + "\",\"displayName\":\"Agencia Sol\","
                        + "\"primaryColor\":\"#112233\",\"footer\":\"Confidencial\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$[-1].id");
  }

  private static String text(byte[] pdf) throws IOException {
    try (PDDocument document = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(document);
    }
  }

  @Test
  void theFeatureDoesNotExistUntilTheFlagIsOnAndTheTemplatesAreOnlyTheirOwners() throws Exception {
    UUID recruiter = account(false, true);
    mvc.perform(authed(get(TEMPLATES), recruiter)).andExpect(status().isNotFound());
    flag("ON");
    try {
      String mine = template(recruiter, "Mi agencia");
      UUID stranger = account(false, true);

      mvc.perform(authed(get(TEMPLATES), recruiter))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.length()").value(1))
          .andExpect(jsonPath("$[0].primaryColor").value("#112233"))
          .andExpect(jsonPath("$[0].hasLogo").value(false));
      mvc.perform(authed(get(TEMPLATES), stranger))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.length()").value(0));
      // BR-CVGEN-03: el candidato no tiene ni la capacidad para verlas.
      mvc.perform(authed(get(TEMPLATES), account(true, false))).andExpect(status().isForbidden());
      mvc.perform(
              json(put(TEMPLATES + "/" + mine), stranger, "{\"name\":\"Robada\",\"version\":1}"))
          .andExpect(status().isNotFound());
      mvc.perform(authed(delete(TEMPLATES + "/" + mine), stranger))
          .andExpect(status().isNotFound());
      mvc.perform(json(post(TEMPLATES), recruiter, "{\"name\":\"x\",\"primaryColor\":\"red\"}"))
          .andExpect(status().isBadRequest());
      mvc.perform(
              json(
                  put(TEMPLATES + "/" + mine),
                  recruiter,
                  "{\"name\":\"Renombrada\",\"version\":1}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$[0].name").value("Renombrada"));
    } finally {
      flag("OFF");
    }
  }

  // BR-CVGEN-04: sin contacto por omisión; con contacto solo si se pide, y cada uno queda
  // registrado.
  @Test
  void aRecruiterGetsTheApplicantsBrandedCvWithoutContactUnlessAskedAndEachExportIsRecorded()
      throws Exception {
    UUID recruiter = account(false, true);
    String job = published(recruiter);
    UUID candidate = candidate();
    String application = apply(candidate, job);
    flag("ON");
    try {
      String template = template(recruiter, "Mi agencia");
      String path = "/api/v1/ats/applications/" + application + "/branded-cv";

      byte[] plain =
          mvc.perform(json(post(path), recruiter, "{\"templateId\":\"" + template + "\"}"))
              .andExpect(status().isOk())
              .andExpect(header().string("Content-Type", "application/pdf"))
              .andExpect(header().string("Cache-Control", "no-store"))
              .andReturn()
              .getResponse()
              .getContentAsByteArray();
      byte[] withContact =
          mvc.perform(
                  json(
                      post(path),
                      recruiter,
                      "{\"templateId\":\"" + template + "\",\"includeContact\":true}"))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsByteArray();

      assertThat(text(plain))
          .contains("Luis Gómez", "Agencia Sol", "Confidencial")
          .doesNotContain(EMAIL, "5555");
      assertThat(text(withContact)).contains("Luis Gómez", EMAIL, "5555 1234");
      assertThat(
              jdbc.queryForList(
                  "select include_contact from branded_cv_exports where recruiter_account_id = ?"
                      + " order by created_at",
                  Boolean.class,
                  recruiter))
          .containsExactly(false, true);
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from audit_log where action = 'BRANDED_CV_EXPORTED' and"
                      + " target_id = ?::uuid",
                  Long.class,
                  application))
          .isEqualTo(2L);
    } finally {
      flag("OFF");
    }
  }

  // BR-CVGEN-01 y 04: ni la postulación de otro reclutador ni su plantilla se pueden usar.
  @Test
  void anotherRecruiterCannotExportTheApplicantNorUseSomeoneElsesTemplate() throws Exception {
    UUID recruiter = account(false, true);
    UUID stranger = account(false, true);
    String application = apply(candidate(), published(recruiter));
    flag("ON");
    try {
      String mine = template(recruiter, "Mía");
      String theirs = template(stranger, "Suya");
      String path = "/api/v1/ats/applications/" + application + "/branded-cv";

      mvc.perform(json(post(path), stranger, "{\"templateId\":\"" + theirs + "\"}"))
          .andExpect(status().isNotFound());
      mvc.perform(json(post(path), recruiter, "{\"templateId\":\"" + theirs + "\"}"))
          .andExpect(status().isNotFound());
      mvc.perform(json(post(path), recruiter, "{}")).andExpect(status().isBadRequest());
      mvc.perform(authed(get(path + "/templates"), stranger)).andExpect(status().isNotFound());
      mvc.perform(authed(get(path + "/templates"), recruiter))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$[0].id").value(mine));
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from branded_cv_exports where recruiter_account_id in (?, ?)",
                  Long.class,
                  recruiter,
                  stranger))
          .isZero();
    } finally {
      flag("OFF");
    }
  }

  @Test
  void theScreensOfferTheFormAndDownloadThePdf() throws Exception {
    UUID recruiter = account(false, true);
    String application = apply(candidate(), published(recruiter));
    flag("ON");
    try {
      String template = template(recruiter, "Mi agencia");
      var login = oidcLogin().idToken(t -> t.subject(recruiter.toString()));

      mvc.perform(get("/app/pipeline/applications/" + application + "/branded-cv").with(login))
          .andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString("Mi agencia")))
          .andExpect(
              content().string(org.hamcrest.Matchers.containsString("Incluir correo y teléfono")));
      mvc.perform(
              post("/app/pipeline/applications/" + application + "/branded-cv")
                  .param("templateId", template)
                  .with(login)
                  .with(csrf()))
          .andExpect(status().isOk())
          .andExpect(header().string("Content-Type", "application/pdf"));
      // Con la bandera apagada el fragmento responde 404 y el detalle no muestra nada.
      flag("OFF");
      mvc.perform(get("/app/pipeline/applications/" + application + "/branded-cv").with(login))
          .andExpect(status().isNotFound());
    } finally {
      flag("OFF");
    }
  }
}
