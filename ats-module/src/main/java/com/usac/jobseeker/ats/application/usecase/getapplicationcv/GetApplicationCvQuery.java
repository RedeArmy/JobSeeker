package com.usac.jobseeker.ats.application.usecase.getapplicationcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** El CV de una postulación, para el reclutador dueño de la vacante; sale del token. */
public record GetApplicationCvQuery(AccountId recruiter, UUID applicationId) {

  public GetApplicationCvQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
