package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Los estados internos en memoria, con la unicidad de nombre por columna que impone la base. */
public final class InMemorySubstages implements SubstageStorePort {

  public final Map<UUID, PipelineSubstage> rows = new LinkedHashMap<>();
  public final Map<UUID, UUID> assignments = new LinkedHashMap<>();

  @Override
  public List<PipelineSubstage> findByJob(UUID jobPostingId) {
    return rows.values().stream()
        .filter(s -> s.jobPostingId().equals(jobPostingId))
        .sorted(
            Comparator.comparing(PipelineSubstage::stage)
                .thenComparingInt(PipelineSubstage::position)
                .thenComparing(s -> s.name().toLowerCase(java.util.Locale.ROOT)))
        .toList();
  }

  @Override
  public Optional<PipelineSubstage> findById(UUID id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public boolean insert(PipelineSubstage substage) {
    if (taken(substage.jobPostingId(), substage.stage(), substage.name(), null)) {
      return false;
    }
    rows.put(substage.id(), substage);
    return true;
  }

  @Override
  public boolean rename(UUID id, String name) {
    PipelineSubstage current = rows.get(id);
    if (current == null || taken(current.jobPostingId(), current.stage(), name, id)) {
      return false;
    }
    rows.put(id, current.renamed(name));
    return true;
  }

  @Override
  public void setPositions(Map<UUID, Integer> positions) {
    positions.forEach(
        (id, position) -> {
          PipelineSubstage s = rows.get(id);
          rows.put(
              id,
              new PipelineSubstage(
                  s.id(), s.jobPostingId(), s.stage(), s.name(), position, s.createdAt()));
        });
  }

  @Override
  public void delete(UUID id) {
    rows.remove(id);
    assignments.values().removeIf(id::equals);
  }

  @Override
  public void assign(UUID applicationId, UUID substageId, Instant now) {
    if (substageId == null) {
      assignments.remove(applicationId);
    } else {
      assignments.put(applicationId, substageId);
    }
  }

  @Override
  public Optional<UUID> substageOf(UUID applicationId) {
    return Optional.ofNullable(assignments.get(applicationId));
  }

  /** Para sembrar un estado sin pasar por el caso de uso. */
  public PipelineSubstage put(
      UUID job, com.usac.jobseeker.ats.domain.model.PipelineStage stage, String name) {
    PipelineSubstage s =
        new PipelineSubstage(
            UUID.randomUUID(),
            job,
            stage,
            name,
            new ArrayList<>(findByJob(job)).size(),
            Instant.EPOCH);
    rows.put(s.id(), s);
    return s;
  }

  private boolean taken(
      UUID job, com.usac.jobseeker.ats.domain.model.PipelineStage stage, String name, UUID except) {
    return rows.values().stream()
        .anyMatch(
            s ->
                !s.id().equals(except)
                    && s.jobPostingId().equals(job)
                    && s.stage() == stage
                    && s.name().equalsIgnoreCase(name));
  }
}
