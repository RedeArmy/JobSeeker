package com.usac.jobseeker.cv.application.usecase.presigncvdownload;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Firma la versión con que se
 * postuló, no la vigente: subir otra después no cambia lo que el reclutador recibió (ADR-0021 §5).
 */
public class PresignCvDownloadService implements PresignCvDownloadUseCase {

  private static final String USE_CASE = "presign_cv_download";

  private final CvVersionLookupPort versions;
  private final ObjectStoragePort storage;
  private final UseCaseMetricsPort metrics;

  public PresignCvDownloadService(
      CvVersionLookupPort versions, ObjectStoragePort storage, UseCaseMetricsPort metrics) {
    this.versions = Objects.requireNonNull(versions, "versions");
    this.storage = Objects.requireNonNull(storage, "storage");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public CvDownload execute(PresignCvDownloadQuery query) {
    Optional<CvVersionLookupPort.CvVersion> found =
        versions.findVersion(query.candidateProfileId(), query.cvFileId());
    if (found.isEmpty()) {
      metrics.count(USE_CASE, "not_found");
      return new CvDownload.NotFound();
    }
    CvVersionLookupPort.CvVersion version = found.get();
    if (version.deleted()) {
      metrics.count(USE_CASE, "deleted");
      return new CvDownload.Deleted();
    }
    metrics.count(USE_CASE, "issued");
    return new CvDownload.Available(
        storage.presignDownload(
            new StoredObjectKey(version.objectKey()), version.displayName(), version.type()));
  }
}
