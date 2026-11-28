package com.usac.jobseeker.ats.application.usecase.reopenapplication;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Reabrir un descarte (D3, BR-TRACK-04). El reclutador sale del token.
 *
 * @param expectedVersion la versión que el reclutador leyó (compare-and-set, §3.1)
 */
public record ReopenApplicationCommand(
    AccountId recruiter, UUID applicationId, long expectedVersion) {

  public ReopenApplicationCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
