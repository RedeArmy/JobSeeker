package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Mover una postulación de columna, con un estado interno opcional dentro de ella (REQ-R-01). El
 * reclutador sale del token.
 *
 * @param expectedVersion la versión que el reclutador leyó (compare-and-set, §3.1)
 * @param substageId el estado interno de la columna de destino, o nulo para dejarla sin etiqueta;
 *     con la misma columna que ya tiene solo cambia la etiqueta, sin mover ni avisar
 */
public record ChangeApplicationStageCommand(
    AccountId recruiter,
    UUID applicationId,
    PipelineStage stage,
    long expectedVersion,
    UUID substageId) {

  /** Sin estado interno: la postulación queda en la columna sin etiqueta. */
  public ChangeApplicationStageCommand(
      AccountId recruiter, UUID applicationId, PipelineStage stage, long expectedVersion) {
    this(recruiter, applicationId, stage, expectedVersion, null);
  }

  public ChangeApplicationStageCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(stage, "stage");
  }
}
