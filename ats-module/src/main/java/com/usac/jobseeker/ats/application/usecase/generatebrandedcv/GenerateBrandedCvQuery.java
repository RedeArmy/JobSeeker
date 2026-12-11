package com.usac.jobseeker.ats.application.usecase.generatebrandedcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Pide el CV de marca de un postulante. `includeContact` es falso por omisión en toda superficie:
 * incluir correo y teléfono es una decisión del reclutador en cada exportación (BR-CVGEN-04).
 */
public record GenerateBrandedCvQuery(
    AccountId recruiter, UUID applicationId, UUID templateId, boolean includeContact) {

  public GenerateBrandedCvQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(templateId, "templateId");
  }
}
