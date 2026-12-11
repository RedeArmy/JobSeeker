package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** El perfil y los archivos de una persona contra el esquema real (REQ-C-05, ADR-0032). */
class JdbcCvPersonalDataTest {

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private boolean storageDown;

  // Del almacén solo se usa la lectura.
  private final ObjectStoragePort storage =
      (ObjectStoragePort)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?>[] {ObjectStoragePort.class},
              (proxy, method, args) -> {
                if (storageDown) {
                  throw new UpstreamUnavailableException("storage", null);
                }
                return Optional.of(args[0].toString().getBytes());
              });

  private final JdbcCvPersonalData data = new JdbcCvPersonalData(jdbc, storage);

  private AccountId personWithFiles() {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id.value())
        .update();
    jdbc.sql(
            "insert into professional_profiles (id, account_id, full_name, profile_photo_key,"
                + " profile_photo_type) values (gen_random_uuid(), :id, 'Ana', :key, 'PNG')")
        .param("id", id.value())
        .param("key", "photo/" + UUID.randomUUID())
        .update();
    jdbc.sql(
            "insert into candidate_profiles (id, account_id, contact_email)"
                + " values (gen_random_uuid(), :id, 'ana@example.test')")
        .param("id", id.value())
        .update();
    jdbc.sql(
            "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
                + " file_type, size_bytes, sha256, is_current, uploaded_at)"
                + " select gen_random_uuid(), id, :key, 'mi cv.pdf', 'PDF', 10, repeat('a', 64),"
                + " true, now() from candidate_profiles where account_id = :id")
        .param("key", "cv/" + UUID.randomUUID())
        .param("id", id.value())
        .update();
    return id;
  }

  @Test
  void theProfileAndTheUploadedFilesAreExportedWithoutStorageKeys() {
    AccountId person = personWithFiles();

    var sections = data.sections(person);
    var files = data.files(person);

    assertThat(sections.get("professionalProfile")).contains("Ana");
    assertThat(sections.get("candidateProfile")).contains("ana@example.test");
    // Sin fila de reclutador la sección sale vacía; con ella, trae empresa y especialización.
    assertThat(sections).containsEntry("recruiterProfile", "[]");
    jdbc.sql(
            "insert into recruiter_profiles (id, account_id, company_name, specialization_areas,"
                + " version, created_at, updated_at) values (gen_random_uuid(), :id, 'Acme',"
                + " '[\"Tech\"]'::jsonb, 1, now(), now())")
        .param("id", person.value())
        .update();
    assertThat(data.sections(person).get("recruiterProfile")).contains("Acme").contains("Tech");
    assertThat(sections.get("cvFiles")).contains("mi cv.pdf").doesNotContain("object_key", "cv/");
    assertThat(sections).containsEntry("experiences", "[]");
    assertThat(files).extracting(f -> f.name()).containsExactly("cv/1-mi cv.pdf", "photo.png");
    assertThat(files.get(0).content().get()).isPresent();

    storageDown = true;
    assertThat(files.get(0).content().get()).isEmpty();
  }
}
