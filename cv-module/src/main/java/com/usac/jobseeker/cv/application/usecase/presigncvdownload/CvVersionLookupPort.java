package com.usac.jobseeker.cv.application.usecase.presigncvdownload;

import com.usac.jobseeker.common.domain.rules.FileType;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida: una versión del CV **también si se borró**, a diferencia de `CvFileStorePort`,
 * cuyas lecturas la tratan como inexistente.
 */
public interface CvVersionLookupPort {

  /**
   * @param objectKey nulo si la versión se borró
   * @param displayName nulo si la versión se borró
   */
  record CvVersion(String objectKey, String displayName, FileType type, boolean deleted) {}

  Optional<CvVersion> findVersion(UUID candidateProfileId, UUID cvFileId);
}
