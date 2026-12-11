package com.usac.jobseeker.ats.application.usecase.listsubstages;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.SubstageStorePort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una vacante ajena no existe
 * para quien pregunta (`404`, BR-VIS-03). Las etiquetas se piden con una sola consulta para todas
 * las postulaciones, con el mismo tope que el pipeline.
 */
public class ListSubstagesService implements ListSubstagesUseCase {

  /** El mismo tope del pipeline (TD-048): las que éste no lista, tampoco se etiquetan aquí. */
  static final int CAP = 1_000;

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final SubstageStorePort substages;
  private final ApplicationStorePort applications;

  public ListSubstagesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      SubstageStorePort substages,
      ApplicationStorePort applications) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.substages = Objects.requireNonNull(substages, "substages");
    this.applications = Objects.requireNonNull(applications, "applications");
  }

  @Override
  public SubstageBoard execute(ListSubstagesQuery query) {
    if (!capabilities.isRecruiter(query.recruiter())) {
      throw new ForbiddenCapabilityException();
    }
    if (jobs.jobStatus(query.recruiter(), query.jobPostingId()).isEmpty()) {
      throw new NotFoundException();
    }
    List<UUID> ids =
        applications.findByJob(query.jobPostingId(), CAP).stream()
            .map(Application::id)
            .map(id -> id.value())
            .toList();
    return new SubstageBoard(substages.findByJob(query.jobPostingId()), substages.substagesOf(ids));
  }
}
