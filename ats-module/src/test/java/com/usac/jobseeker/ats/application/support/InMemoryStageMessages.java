package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Los mensajes por columna en memoria. */
public final class InMemoryStageMessages implements StageMessageStorePort {

  public final Map<UUID, Map<PipelineStage, String>> rows = new HashMap<>();

  @Override
  public Map<PipelineStage, String> findByJob(UUID jobPostingId) {
    return new EnumMap<>(rows.getOrDefault(jobPostingId, new EnumMap<>(PipelineStage.class)));
  }

  @Override
  public Optional<String> find(UUID jobPostingId, PipelineStage stage) {
    return Optional.ofNullable(rows.getOrDefault(jobPostingId, Map.of()).get(stage));
  }

  @Override
  public void upsert(UUID jobPostingId, PipelineStage stage, String body, Instant now) {
    rows.computeIfAbsent(jobPostingId, k -> new EnumMap<>(PipelineStage.class)).put(stage, body);
  }

  @Override
  public void delete(UUID jobPostingId, PipelineStage stage) {
    rows.getOrDefault(jobPostingId, new EnumMap<>(PipelineStage.class)).remove(stage);
  }
}
