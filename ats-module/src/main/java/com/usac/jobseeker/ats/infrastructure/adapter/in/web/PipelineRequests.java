package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Los cuerpos de los movimientos del reclutador. Todos llevan la versión que se leyó: sin ella no
 * se sabe si otro cambio llegó antes (`409 STALE_STATE`).
 */
interface PipelineRequests {

  String VERSION = "La versión de la postulación que se leyó. Obligatoria.";

  /** Mover de columna. */
  @Schema(name = "ChangeStageRequest")
  record Stage(
      @Schema(
              description = "La columna de destino.",
              allowableValues = {"NEW", "REVIEW", "INTERVIEW", "OFFER"})
          String stage,
      @Schema(description = VERSION) Long version) {}

  /** Contratar o descartar. */
  @Schema(name = "DecisionRequest")
  record Decision(
      @Schema(allowableValues = {"HIRED", "REJECTED"}) String decision,
      @Schema(
              description =
                  "Obligatorio al descartar y prohibido al contratar (D5). Nunca lo ve el candidato.",
              allowableValues = {"NOT_A_FIT", "POSITION_FILLED", "CANDIDATE_UNRESPONSIVE", "OTHER"})
          String reason,
      @Schema(description = VERSION) Long version) {}

  /** Reabrir un descarte. */
  @Schema(name = "ReopenRequest")
  record Reopen(@Schema(description = VERSION) Long version) {}
}
