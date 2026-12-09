package com.usac.jobseeker.ats.application.usecase.downloadanswerfile;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Quién pide descargar un archivo de respuesta, de qué postulación y cuál. */
public record DownloadAnswerFileQuery(AccountId viewer, UUID applicationId, UUID fileId) {

  public DownloadAnswerFileQuery {
    Objects.requireNonNull(viewer, "viewer");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(fileId, "fileId");
  }
}
