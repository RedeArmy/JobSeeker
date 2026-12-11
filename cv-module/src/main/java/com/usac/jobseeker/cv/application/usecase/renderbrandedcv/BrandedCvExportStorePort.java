package com.usac.jobseeker.cv.application.usecase.renderbrandedcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import java.time.Instant;
import java.util.UUID;

/** Puerto de salida de `branded_cv_exports`: quién exportó qué, sin el PDF (BR-CVGEN-04). */
public interface BrandedCvExportStorePort {

  void insert(
      UUID id,
      UUID templateId,
      AccountId recruiter,
      CandidateProfileId candidate,
      boolean includeContact,
      Instant now);
}
