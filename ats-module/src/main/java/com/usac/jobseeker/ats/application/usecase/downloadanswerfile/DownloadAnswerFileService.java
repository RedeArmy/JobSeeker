package com.usac.jobseeker.ats.application.usecase.downloadanswerfile;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

public class DownloadAnswerFileService implements DownloadAnswerFileUseCase {

  private static final String NOT_FOUND = "not_found";

  private static final String USE_CASE = "download_answer_file";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final AnswerFileStorePort files;
  private final ObjectStoragePort storage;
  private final UseCaseMetricsPort metrics;
  private final AuditPort audit;

  public DownloadAnswerFileService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      AnswerFileStorePort files,
      ObjectStoragePort storage,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.files = Objects.requireNonNull(files, "files");
    this.storage = Objects.requireNonNull(storage, "storage");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  // Escribe: entregar el archivo de un candidato a un reclutador queda registrado (REQ-P-04), como
  // su CV. Para el propio candidato no hay nada que registrar.
  @Override
  @Transactional
  public URI execute(DownloadAnswerFileQuery query) {
    Application application =
        applications
            .findById(new ApplicationId(query.applicationId()))
            .orElseThrow(() -> failed(NOT_FOUND));
    boolean candidate = application.candidateAccountId().equals(query.viewer());
    // BR-ACCT-05: quien es el candidato de la postulación nunca la ve como reclutador.
    boolean recruiter =
        !candidate
            && capabilities.isRecruiter(query.viewer())
            && jobs.jobStatus(query.viewer(), application.jobPostingId()).isPresent();
    if (!candidate && !recruiter) {
      throw failed(NOT_FOUND);
    }
    AnswerFile file =
        files
            .findById(query.fileId())
            .filter(f -> application.id().equals(f.application()))
            .orElseThrow(() -> failed(NOT_FOUND));
    if (file.erased()) {
      metrics.count(USE_CASE, "gone");
      throw new GoneException();
    }
    URI url =
        storage.presignDownload(
            new StoredObjectKey(file.objectKey()), file.displayName(), file.type());
    if (recruiter) {
      audit.append(
          new AuditEntry(
              query.viewer(),
              "APPLICANT_FILE_ACCESSED",
              "APPLICATION",
              query.applicationId(),
              Map.of()));
    }
    metrics.count(USE_CASE, "issued");
    return url;
  }

  private NotFoundException failed(String outcome) {
    metrics.count(USE_CASE, outcome);
    return new NotFoundException();
  }
}
