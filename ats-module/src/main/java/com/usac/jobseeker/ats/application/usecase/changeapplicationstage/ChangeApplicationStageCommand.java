package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Mover una postulación de columna. El reclutador sale del token.
 *
 * @param expectedVersion la versión que el reclutador leyó (compare-and-set, §3.1)
 */
public record ChangeApplicationStageCommand(
    AccountId recruiter, UUID applicationId, PipelineStage stage, long expectedVersion) {

  public ChangeApplicationStageCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(stage, "stage");
  }
}
