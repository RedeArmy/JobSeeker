package com.usac.jobseeker.ats.application.usecase.listapplicationnotes;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Las notas internas de una postulación de una vacante propia. */
public record ListApplicationNotesQuery(AccountId recruiter, UUID applicationId) {

  public ListApplicationNotesQuery {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
