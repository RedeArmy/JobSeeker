package com.usac.jobseeker.app.infrastructure.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.application.storage.ObjectPage;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Sub-paso 6 del TDD de job §10.9 de punta a punta: subir el archivo, usarlo como respuesta al
 * postular (API y pantalla), y que solo el candidato y el dueño de la vacante lo descarguen. El
 * almacén y el antivirus son dobles en memoria: el contrato real con SeaweedFS y ClamAV lo cubren
 * las pruebas del CV y {@code ClamAvContractTest}.
 */
@Import(AnswerFileIntegrationTest.Doubles.class)
class AnswerFileIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String POSTINGS = "/api/v1/job/postings";
  private static final byte[] PDF = "%PDF-1.7\ncarta\n%%EOF".getBytes(StandardCharsets.UTF_8);

  /** Almacén y antivirus en memoria; el antivirus marca lo que traiga la cadena EICAR. */
  @TestConfiguration(proxyBeanMethods = false)
  static class Doubles {
    @Bean
    @Primary
    ObjectStoragePort memoryStorage() {
      return new ObjectStoragePort() {
        private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

        @Override
        public StoredObjectKey put(FilePurpose purpose, byte[] content, FileType type) {
          StoredObjectKey key = StoredObjectKey.random(purpose);
          objects.put(key.value(), content);
          return key;
        }

        @Override
        public URI presignDownload(StoredObjectKey key, String displayName, FileType type) {
          return URI.create("https://almacen.test/" + key.value());
        }

        @Override
        public Optional<byte[]> get(StoredObjectKey key) {
          return Optional.ofNullable(objects.get(key.value()));
        }

        @Override
        public void delete(StoredObjectKey key) {
          objects.remove(key.value());
        }

        @Override
        public boolean exists(StoredObjectKey key) {
          return objects.containsKey(key.value());
        }

        @Override
        public ObjectPage list(FilePurpose purpose, String startAfter, int maxKeys) {
          return new ObjectPage(java.util.List.of(), false);
        }
      };
    }

    @Bean
    @Primary
    MalwareScanPort memoryScanner() {
      return content ->
          new String(content, StandardCharsets.ISO_8859_1).contains("EICAR")
              ? new MalwareScanPort.ScanVerdict.Infected("Eicar-Test-Signature")
              : new MalwareScanPort.ScanVerdict.Clean();
    }
  }

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;

  private <B extends AbstractMockHttpServletRequestBuilder<B>> B authed(B request, UUID account) {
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

  // Publicada con una sola pregunta, de archivo y obligatoria.
  private String publishedWithFileQuestion(UUID owner) throws Exception {
    String body =
        mvc.perform(
                json(
                    post(POSTINGS),
                    owner,
                    "{\"title\":\"Backend\",\"description\":\"Java\",\"version\":0}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(body, "$.id");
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
    mvc.perform(
            json(
                put(POSTINGS + "/" + id + "/questions"),
                owner,
                "{\"questions\":[{\"type\":\"FILE_UPLOAD\",\"prompt\":\"Adjunta tu carta\","
                    + "\"required\":true}],\"version\":3}"))
        .andExpect(status().isOk());
    return id;
  }

  private UUID candidate() throws Exception {
    UUID id = account(true, false);
    mvc.perform(
            json(
                put("/api/v1/me/professional-profile"),
                id,
                "{\"fullName\":\"Ana Ejemplo\",\"headline\":\"Backend\",\"version\":0}"))
        .andExpect(status().isCreated());
    mvc.perform(
            json(
                put("/api/v1/me/candidate-profile"),
                id,
                "{\"contactEmail\":\"ana@example.test\",\"version\":0}"))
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

  private void pilotFor(UUID account) throws Exception {
    String flag = "/api/v1/admin/feature-flags/application-questions";
    mvc.perform(json(put(flag), OPERATOR, "{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(authed(put(flag + "/accounts/" + account), OPERATOR))
        .andExpect(status().isNoContent());
  }

  private String upload(UUID who, String name, byte[] bytes) throws Exception {
    String body =
        mvc.perform(
                authed(
                    multipart("/api/v1/ats/answer-files")
                        .file(new MockMultipartFile("file", name, "application/pdf", bytes)),
                    who))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.mediaType").value("application/pdf"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  private String fingerprint(UUID candidate, String job) throws Exception {
    String form =
        mvc.perform(authed(get("/api/v1/ats/jobs/" + job + "/application-form"), candidate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.questions[0].type").value("FILE_UPLOAD"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(form, "$.fingerprint");
  }

  @Test
  void theUploadedFileAnswersTheQuestionAndOnlyTheTwoPartiesDownloadIt() throws Exception {
    UUID owner = account(false, true);
    pilotFor(owner);
    String job = publishedWithFileQuestion(owner);
    UUID ana = candidate();
    UUID stranger = account(true, true);
    String fingerprint = fingerprint(ana, job);

    // Sin archivo la obligatoria falta; con un id ajeno o inventado no vale.
    mvc.perform(
            json(
                post("/api/v1/ats/jobs/" + job + "/applications"),
                ana,
                "{\"fingerprint\":\"" + fingerprint + "\",\"answers\":[]}"))
        .andExpect(status().isBadRequest());
    String theirs = upload(stranger, "otra.pdf", PDF);
    mvc.perform(
            json(
                post("/api/v1/ats/jobs/" + job + "/applications"),
                ana,
                "{\"fingerprint\":\""
                    + fingerprint
                    + "\",\"answers\":[{\"position\":0,\"values\":[\""
                    + theirs
                    + "\"]}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("answers[0]"));

    String file = upload(ana, "Mi carta.pdf", PDF);
    String sent =
        mvc.perform(
                json(
                    post("/api/v1/ats/jobs/" + job + "/applications"),
                    ana,
                    "{\"fingerprint\":\""
                        + fingerprint
                        + "\",\"answers\":[{\"position\":0,\"values\":[\""
                        + file
                        + "\"]}]}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String application = JsonPath.read(sent, "$.id");
    String download =
        "/api/v1/ats/applications/" + application + "/answer-files/" + file + "/download";

    // El reclutador ve el nombre (nunca la clave) y descarga por una URL firmada.
    mvc.perform(authed(get("/api/v1/ats/applications/" + application), owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.answers[0].type").value("FILE_UPLOAD"))
        .andExpect(jsonPath("$.answers[0].file.name").value("Mi carta.pdf"))
        .andExpect(jsonPath("$.answers[0].file.objectKey").doesNotExist());
    mvc.perform(authed(get(download), owner))
        .andExpect(status().isFound())
        .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
        .andExpect(
            header().string("Location", Matchers.startsWith("https://almacen.test/answer/")));
    mvc.perform(authed(get(download), ana)).andExpect(status().isFound());
    // Para cualquier otro no existe; y un archivo usado ya no sirve en otra respuesta.
    mvc.perform(authed(get(download), stranger)).andExpect(status().isNotFound());
    mvc.perform(authed(get(download), account(false, true))).andExpect(status().isNotFound());

    // Las pantallas del candidato y del reclutador lo enlazan.
    var session = oidcLogin().idToken(t -> t.subject(ana.toString()));
    mvc.perform(get("/app/applications/" + application).with(session))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Mi carta.pdf")))
        .andExpect(content().string(Matchers.containsString("answer-files/" + file + "/download")));
    mvc.perform(
            get("/app/applications/" + application + "/answer-files/" + file + "/download")
                .with(session))
        .andExpect(status().isFound());
  }

  @Test
  void theUploadRefusesWhatIsNotAnAcceptableFile() throws Exception {
    UUID ana = account(true, false);

    mvc.perform(
            authed(
                multipart("/api/v1/ats/answer-files")
                    .file(
                        new MockMultipartFile(
                            "file", "virus.pdf", "application/pdf", "%PDF-1.7 EICAR".getBytes())),
                ana))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.error.code").value("FILE_REJECTED"));
    mvc.perform(
            authed(
                multipart("/api/v1/ats/answer-files")
                    .file(
                        new MockMultipartFile(
                            "file", "tool.exe", "application/pdf", "MZ-no-es-pdf".getBytes())),
                ana))
        .andExpect(status().isUnprocessableContent());
    mvc.perform(authed(multipart("/api/v1/ats/answer-files"), ana))
        .andExpect(status().isBadRequest());
    // Sin la capacidad de candidato no se sube.
    mvc.perform(
            authed(
                multipart("/api/v1/ats/answer-files")
                    .file(new MockMultipartFile("file", "c.pdf", "application/pdf", PDF)),
                account(false, true)))
        .andExpect(status().isForbidden());
  }

  // La pantalla envía el archivo junto con el formulario (`multipart`) y llega como respuesta.
  @Test
  void theScreenSubmitsTheFileTogetherWithTheForm() throws Exception {
    UUID owner = account(false, true);
    pilotFor(owner);
    String job = publishedWithFileQuestion(owner);
    UUID ana = candidate();
    String fingerprint = fingerprint(ana, job);
    var session = oidcLogin().idToken(t -> t.subject(ana.toString()));

    mvc.perform(
            multipart("/app/jobs/" + job + "/application")
                .file(new MockMultipartFile("f0", "carta.pdf", "application/pdf", PDF))
                .param("fingerprint", fingerprint)
                .with(session)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Postulación enviada")));
    Integer attached =
        jdbc.queryForObject(
            "select count(*) from answer_files where owner_account_id = ? and application_id"
                + " is not null",
            Integer.class,
            ana);
    org.assertj.core.api.Assertions.assertThat(attached).isOne();
  }
}
