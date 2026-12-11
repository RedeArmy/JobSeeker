package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * BR-ACCT-07 y 08 de punta a punta: la empresa y especialización del reclutador, la bandera, que el
 * perfil público exige una vacante publicada y que nunca sale contacto ni la cuenta. Lo que los
 * dobles no pueden: la tabla real, las cadenas de seguridad y las plantillas.
 */
class RecruiterPublicProfileIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String FLAG = "/api/v1/admin/feature-flags/recruiter-public-profile";
  private static final String ME = "/api/v1/me/recruiter-profile";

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

  private UUID account(boolean recruiter) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into accounts (id, is_candidate_enabled, is_recruiter_enabled) values (?, ?, ?)",
        id,
        !recruiter,
        recruiter);
    return id;
  }

  private void flag(String state) throws Exception {
    mvc.perform(json(put(FLAG), OPERATOR, "{\"state\":\"" + state + "\"}"))
        .andExpect(status().isNoContent());
  }

  private String publish(UUID owner) throws Exception {
    String id =
        JsonPath.read(
            mvc.perform(
                    json(
                        post("/api/v1/job/postings"),
                        owner,
                        "{\"title\":\"Con perfil\",\"description\":\"Java\",\"version\":0}"))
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

  private String professional(UUID owner) throws Exception {
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                owner,
                "{\"fullName\":\"Ana Pérez\",\"headline\":\"Reclutadora técnica\","
                    + "\"bio\":\"Busco talento\",\"version\":0}"))
        .andExpect(status().is2xxSuccessful());
    return jdbc.queryForObject(
        "select id::text from professional_profiles where account_id = ?", String.class, owner);
  }

  @Test
  void theOwnProfileIsEditableWithVersionsAndOnlyForRecruiters() throws Exception {
    UUID recruiter = account(true);

    mvc.perform(authed(get(ME), recruiter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(0));
    mvc.perform(
            json(
                put(ME),
                recruiter,
                "{\"company\":\"Acme\",\"specializations\":[\"Tech\"],\"version\":0}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
    mvc.perform(
            json(put(ME), recruiter, "{\"company\":\"Otra\",\"specializations\":[],\"version\":0}"))
        .andExpect(status().isConflict());
    mvc.perform(
            json(
                put(ME),
                recruiter,
                "{\"company\":\"Acme\",\"specializations\":[\"a\",\"A\"],\"version\":1}"))
        .andExpect(status().isBadRequest());
    mvc.perform(authed(get(ME), account(false))).andExpect(status().isForbidden());
  }

  @Test
  void thePublicProfileNeedsTheFlagAPublishedPostingAndNeverShowsContact() throws Exception {
    UUID recruiter = account(true);
    UUID viewer = account(false);
    mvc.perform(
            json(
                put(ME),
                recruiter,
                "{\"company\":\"Acme\",\"specializations\":[\"Tech\"],\"version\":0}"))
        .andExpect(status().isOk());
    String publicId = professional(recruiter);
    String posting = publish(recruiter);

    // Bandera apagada: ni la tarjeta ni el perfil existen.
    mvc.perform(authed(get("/api/v1/job/recruiters/" + publicId), viewer))
        .andExpect(status().isNotFound());
    mvc.perform(authed(get("/api/v1/job/postings/" + posting + "/recruiter"), viewer))
        .andExpect(status().isNotFound());

    flag("ON");
    String body =
        mvc.perform(authed(get("/api/v1/job/recruiters/" + publicId), viewer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("Ana Pérez"))
            .andExpect(jsonPath("$.company").value("Acme"))
            .andExpect(jsonPath("$.specializations[0]").value("Tech"))
            .andExpect(jsonPath("$.hasPhoto").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();
    // Nunca la cuenta de nadie ni un dato de contacto.
    assertThat(body)
        .doesNotContain(recruiter.toString())
        .doesNotContain("email")
        .doesNotContain("phone");
    mvc.perform(authed(get("/api/v1/job/postings/" + posting + "/recruiter"), viewer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(publicId));
    // Sin foto: la imagen no existe, y la pantalla usa la de por omisión.
    mvc.perform(authed(get("/api/v1/job/recruiters/" + publicId + "/photo"), viewer))
        .andExpect(status().isNotFound());

    // BR-ACCT-08: sin vacante publicada el perfil desaparece para los demás.
    mvc.perform(
            json(
                post("/api/v1/job/postings/" + posting + "/transitions"),
                recruiter,
                "{\"to\":\"CLOSED\",\"version\":3}"))
        .andExpect(status().isOk());
    mvc.perform(authed(get("/api/v1/job/recruiters/" + publicId), viewer))
        .andExpect(status().isNotFound());
    flag("OFF");
  }

  @Test
  void theScreensRenderTheCardAndThePageWithTheDefaultAvatar() throws Exception {
    UUID recruiter = account(true);
    UUID viewer = account(false);
    String publicId = professional(recruiter);
    String posting = publish(recruiter);
    flag("ON");

    mvc.perform(
            get("/app/recruiters/" + publicId)
                .with(oidcLogin().idToken(t -> t.subject(viewer.toString()))))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Ana Pérez")))
        .andExpect(
            content().string(org.hamcrest.Matchers.containsString("/img/default-avatar.svg")));
    mvc.perform(
            get("/app/jobs/" + posting + "/recruiter")
                .with(oidcLogin().idToken(t -> t.subject(viewer.toString()))))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Publicada por")));
    mvc.perform(
            get("/app/recruiters/" + UUID.randomUUID())
                .with(oidcLogin().idToken(t -> t.subject(viewer.toString()))))
        .andExpect(status().isNotFound());
    flag("OFF");
  }
}
