package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de los mensajes por columna de una vacante (REQ-R-06). */
public interface StageMessageStorePort {

  /** Los mensajes de la vacante, por columna. */
  Map<PipelineStage, String> findByJob(UUID jobPostingId);

  Optional<String> find(UUID jobPostingId, PipelineStage stage);

  /** Crea o reemplaza el de esa columna. */
  void upsert(UUID jobPostingId, PipelineStage stage, String body, Instant now);

  void delete(UUID jobPostingId, PipelineStage stage);
}
