package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.ObjectPage;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.rules.FileType;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.CvDownload;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadQuery;
import com.usac.jobseeker.cv.application.usecase.presigncvdownload.PresignCvDownloadService;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Firmar la versión con que se postuló, contra Postgres real (ADR-0021 §3): disponible, borrada al
 * anonimizar (para el `410` de `ats`) o inexistente para ese perfil.
 */
class PresignCvDownloadTest {

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final List<String> signed = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final PresignCvDownloadService service =
      new PresignCvDownloadService(
          new JdbcCvFileRepository(jdbc), new SigningStorage(), (u, o) -> metrics.add(o));

  private UUID profile() {
    UUID account = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account)
        .update();
    UUID profile = UUID.randomUUID();
    jdbc.sql(
            "insert into candidate_profiles (id, account_id, contact_email)"
                + " values (:id, :account, 'a@b.co')")
        .param("id", profile)
        .param("account", account)
        .update();
    return profile;
  }

  private UUID version(UUID profile, boolean deleted) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name,"
                + " file_type, size_bytes, sha256, is_current, uploaded_at, deleted_at)"
                + " values (:id, :profile, :key, :name, 'PDF', 10, repeat('a', 64), false, now(),"
                + " :deletedAt)")
        .param("id", id)
        .param("profile", profile)
        .param("key", deleted ? null : "cv/" + UUID.randomUUID())
        .param("name", deleted ? null : "CV Ana.pdf")
        .param("deletedAt", deleted ? java.sql.Timestamp.from(java.time.Instant.now()) : null)
        .update();
    return id;
  }

  @Test
  void aLiveVersionIsSignedWithItsKeyNameAndType() {
    UUID profile = profile();
    UUID version = version(profile, false);

    CvDownload result = service.execute(new PresignCvDownloadQuery(profile, version));

    assertThat(result).isInstanceOf(CvDownload.Available.class);
    assertThat(signed).singleElement().satisfies(s -> assertThat(s).endsWith("|CV Ana.pdf|PDF"));
    assertThat(metrics).containsExactly("issued");
  }

  // BR-DATA-05: la versión borrada al anonimizar no se firma y se distingue de una inexistente.
  @Test
  void aVersionDeletedOnAnonymizationIsGoneNotMissing() {
    UUID profile = profile();
    UUID version = version(profile, true);

    assertThat(service.execute(new PresignCvDownloadQuery(profile, version)))
        .isInstanceOf(CvDownload.Deleted.class);
    assertThat(signed).isEmpty();
    assertThat(metrics).containsExactly("deleted");
  }

  @Test
  void anotherProfilesVersionOrAnUnknownOneDoesNotExist() {
    UUID version = version(profile(), false);

    assertThat(service.execute(new PresignCvDownloadQuery(profile(), version)))
        .isInstanceOf(CvDownload.NotFound.class);
    assertThat(service.execute(new PresignCvDownloadQuery(profile(), UUID.randomUUID())))
        .isInstanceOf(CvDownload.NotFound.class);
    assertThat(signed).isEmpty();
  }

  /** Solo firma: el resto del almacén no se usa al descargar. */
  private final class SigningStorage implements ObjectStoragePort {

    @Override
    public URI presignDownload(StoredObjectKey key, String displayName, FileType type) {
      signed.add(key.value() + "|" + displayName + "|" + type);
      return URI.create("https://almacen.example/firmada");
    }

    @Override
    public StoredObjectKey put(FilePurpose purpose, byte[] content, FileType type) {
      throw new UnsupportedOperationException();
    }

    @Override
    public java.util.Optional<byte[]> get(StoredObjectKey key) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(StoredObjectKey key) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean exists(StoredObjectKey key) {
      throw new UnsupportedOperationException();
    }

    @Override
    public ObjectPage list(FilePurpose purpose, String startAfter, int maxKeys) {
      throw new UnsupportedOperationException();
    }
  }
}
