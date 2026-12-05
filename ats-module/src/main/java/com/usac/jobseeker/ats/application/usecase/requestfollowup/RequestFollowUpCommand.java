package com.usac.jobseeker.ats.application.usecase.requestfollowup;

import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Pedir más información sobre una postulación de una vacante propia (BR-FUP-01). */
public record RequestFollowUpCommand(
    AccountId recruiter, UUID applicationId, List<FollowUpRequest.ItemDraft> items) {

  public RequestFollowUpCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
    items =
        items == null
            ? List.of()
            : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(items));
  }
}
