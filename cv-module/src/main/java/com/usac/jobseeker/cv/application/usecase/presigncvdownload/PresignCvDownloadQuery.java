package com.usac.jobseeker.cv.application.usecase.presigncvdownload;

import java.util.Objects;
import java.util.UUID;

/**
 * Qué versión del CV firmar. Interna, para `ats`: la autorización depende de la postulación, que
 * `cv` no conoce (ARCH-06), así que la hace `ats` antes de pedirla (ADR-0021 §3).
 *
 * @param candidateProfileId el perfil dueño de la versión: una versión de otro perfil no existe
 */
public record PresignCvDownloadQuery(UUID candidateProfileId, UUID cvFileId) {

  public PresignCvDownloadQuery {
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
    Objects.requireNonNull(cvFileId, "cvFileId");
  }
}
