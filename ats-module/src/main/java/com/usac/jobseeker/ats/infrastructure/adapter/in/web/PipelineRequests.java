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
      @Schema(description = VERSION) Long version,
      @Schema(
              description =
                  "Opcional: el estado interno de esa columna (`/api/v1/ats/jobs/{id}/substages`)."
                      + " Con la misma columna que ya tiene solo cambia la etiqueta. Nunca lo ve el"
                      + " candidato.")
          java.util.UUID substageId) {

    /** Sin estado interno: la postulación queda en la columna sin etiqueta. */
    public Stage(String stage, Long version) {
      this(stage, version, null);
    }
  }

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

  /** Crear o renombrar un estado interno. */
  @Schema(name = "SubstageRequest")
  record Substage(
      @Schema(
              description = "La columna; solo al crear.",
              allowableValues = {"NEW", "REVIEW", "INTERVIEW", "OFFER"})
          String stage,
      @Schema(description = "De 1 a 60 caracteres.", example = "Pendiente de aprobar sueldo")
          String name) {}

  /** El orden nuevo de todos los estados de una columna. */
  @Schema(name = "SubstageOrderRequest")
  record SubstageOrder(
      @Schema(allowableValues = {"NEW", "REVIEW", "INTERVIEW", "OFFER"}) String stage,
      @Schema(description = "Todos los estados de la columna, en el orden deseado.")
          java.util.List<java.util.UUID> ids) {}

  /** Reabrir un descarte. */
  @Schema(name = "ReopenRequest")
  record Reopen(@Schema(description = VERSION) Long version) {}
}
