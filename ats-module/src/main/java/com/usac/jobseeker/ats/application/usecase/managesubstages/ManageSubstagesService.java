package com.usac.jobseeker.ats.application.usecase.managesubstages;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.SubstageStorePort;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-R-01 y BR-TRACK-03: el
 * reclutador define estados internos **dentro** de las cuatro columnas fijas; nunca crea ni
 * renombra una columna, y el candidato no los ve. Solo quien gestiona la vacante los toca, y una
 * vacante ajena no existe para él (`404`, BR-VIS-03).
 */
public class ManageSubstagesService implements ManageSubstagesUseCase {

  private static final String USE_CASE = "manage_substages";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final SubstageStorePort substages;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public ManageSubstagesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      SubstageStorePort substages,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.substages = Objects.requireNonNull(substages, "substages");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public List<PipelineSubstage> execute(ManageSubstagesCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    if (jobs.jobStatus(command.recruiter(), command.jobPostingId()).isEmpty()) {
      throw failed("not_found", new NotFoundException());
    }
    List<PipelineSubstage> current = substages.findByJob(command.jobPostingId());
    switch (command) {
      case ManageSubstagesCommand.Add add -> add(add, current);
      case ManageSubstagesCommand.Rename rename -> rename(rename, current);
      case ManageSubstagesCommand.Reorder reorder -> reorder(reorder, current);
      case ManageSubstagesCommand.Remove remove -> remove(remove, current);
    }
    metrics.count(USE_CASE, command.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
    return substages.findByJob(command.jobPostingId());
  }

  private void add(ManageSubstagesCommand.Add add, List<PipelineSubstage> current) {
    String name = PipelineSubstage.cleanName(add.name());
    long inStage = current.stream().filter(s -> s.stage() == add.stage()).count();
    if (inStage >= PipelineSubstage.MAX_PER_STAGE
        || current.size() >= PipelineSubstage.MAX_PER_JOB) {
      throw failed(
          "limit", new ValidationFailedException(List.of(new FieldViolation("stage", "TOO_MANY"))));
    }
    PipelineSubstage created =
        new PipelineSubstage(
            ids.get(), add.jobPostingId(), add.stage(), name, (int) inStage, clock.instant());
    if (!substages.insert(created)) {
      throw failed("duplicate", new AlreadyExistsException());
    }
  }

  private void rename(ManageSubstagesCommand.Rename rename, List<PipelineSubstage> current) {
    PipelineSubstage target = requireOf(rename.substageId(), current);
    if (!substages.rename(target.id(), PipelineSubstage.cleanName(rename.name()))) {
      throw failed("duplicate", new AlreadyExistsException());
    }
  }

  // El orden se manda completo: así no hay estados sin posición ni dos con la misma.
  private void reorder(ManageSubstagesCommand.Reorder reorder, List<PipelineSubstage> current) {
    Set<UUID> inStage = new HashSet<>();
    current.stream().filter(s -> s.stage() == reorder.stage()).forEach(s -> inStage.add(s.id()));
    if (reorder.orderedIds().size() != inStage.size()
        || !inStage.equals(new HashSet<>(reorder.orderedIds()))) {
      throw failed(
          "invalid",
          new ValidationFailedException(List.of(new FieldViolation("orderedIds", "INVALID"))));
    }
    Map<UUID, Integer> positions = new HashMap<>();
    for (int i = 0; i < reorder.orderedIds().size(); i++) {
      positions.put(reorder.orderedIds().get(i), i);
    }
    substages.setPositions(positions);
  }

  private void remove(ManageSubstagesCommand.Remove remove, List<PipelineSubstage> current) {
    substages.delete(requireOf(remove.substageId(), current).id());
  }

  // Un estado de otra vacante no existe para quien llama.
  private PipelineSubstage requireOf(UUID id, List<PipelineSubstage> current) {
    return current.stream()
        .filter(s -> s.id().equals(id))
        .findFirst()
        .orElseThrow(() -> failed("not_found", new NotFoundException()));
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
