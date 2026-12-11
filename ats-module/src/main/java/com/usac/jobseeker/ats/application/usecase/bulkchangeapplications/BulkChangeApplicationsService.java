package com.usac.jobseeker.ats.application.usecase.bulkchangeapplications;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand.Action;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand.Item;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageCommand;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageUseCase;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationUseCase;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-R-05: mover o descartar
 * varias postulaciones de una vacante propia, con un tope de {@value
 * BulkChangeApplicationsCommand#MAX_ITEMS}.
 *
 * <p>**No es transaccional a propósito.** Cada postulación pasa por el mismo caso de uso que la
 * acción individual, en su **propia** transacción, así que cada una guarda su historial, su evento,
 * su foto del puntaje y su auditoría, y una que falla (versión vieja, estado no válido) no tumba ni
 * deshace a las demás. En una sola transacción, un fallo marcaría todo para deshacer. Por eso el
 * resultado es **por postulación** y nunca un éxito global.
 */
public class BulkChangeApplicationsService implements BulkChangeApplicationsUseCase {

  private static final String USE_CASE = "bulk_change_applications";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final FeatureFlagsPort flags;
  private final Moves moves;
  private final UseCaseMetricsPort metrics;

  /** Los dos movimientos individuales que se reutilizan. */
  public record Moves(ChangeApplicationStageUseCase stage, DecideApplicationUseCase decide) {}

  public BulkChangeApplicationsService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      FeatureFlagsPort flags,
      Moves moves,
      UseCaseMetricsPort metrics) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.moves = Objects.requireNonNull(moves, "moves");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public List<Outcome> execute(BulkChangeApplicationsCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    // ADR-0033: mientras se valida en el piloto, el lote no existe para quien no lo tiene.
    if (!flags.isEnabledFor(FeatureFlags.BULK_APPLICATION_ACTIONS, command.recruiter())) {
      throw failed("disabled", new NotFoundException());
    }
    if (jobs.jobStatus(command.recruiter(), command.jobPostingId()).isEmpty()) {
      throw failed("not_found", new NotFoundException());
    }
    requireValidItems(command.items());
    List<Outcome> outcomes = new ArrayList<>();
    for (Item item : command.items()) {
      outcomes.add(new Outcome(item.applicationId(), apply(command, item)));
    }
    metrics.count(USE_CASE, "ok");
    return outcomes;
  }

  // De 1 a 50 y sin repetidas: una repetida chocaría con su propia versión nueva.
  private void requireValidItems(List<Item> items) {
    if (items.isEmpty()) {
      throw failed(
          "invalid",
          new ValidationFailedException(List.of(new FieldViolation("items", "REQUIRED"))));
    }
    Set<UUID> seen = new HashSet<>();
    boolean repeated = items.stream().anyMatch(i -> !seen.add(i.applicationId()));
    if (items.size() > BulkChangeApplicationsCommand.MAX_ITEMS || repeated) {
      throw failed(
          "invalid",
          new ValidationFailedException(
              List.of(new FieldViolation("items", repeated ? "DUPLICATED" : "TOO_MANY"))));
    }
  }

  private Result apply(BulkChangeApplicationsCommand command, Item item) {
    // Solo las de esta vacante: una de otra no existe para quien llama.
    boolean ofThisJob =
        applications
            .findById(new ApplicationId(item.applicationId()))
            .filter(a -> a.jobPostingId().equals(command.jobPostingId()))
            .isPresent();
    if (!ofThisJob) {
      return Result.NOT_FOUND;
    }
    try {
      switch (command.action()) {
        case Action.Move move ->
            moves
                .stage()
                .execute(
                    new ChangeApplicationStageCommand(
                        command.recruiter(),
                        item.applicationId(),
                        move.stage(),
                        item.expectedVersion()));
        case Action.Reject reject ->
            moves
                .decide()
                .execute(
                    new DecideApplicationCommand(
                        command.recruiter(),
                        item.applicationId(),
                        DecideApplicationCommand.Decision.REJECTED,
                        reject.reason(),
                        item.expectedVersion()));
      }
      return Result.OK;
    } catch (StaleStateException _) {
      return Result.STALE_STATE;
    } catch (InvalidTransitionException _) {
      return Result.INVALID_TRANSITION;
    } catch (InvalidStateException _) {
      return Result.INVALID_STATE;
    } catch (NotFoundException _) {
      return Result.NOT_FOUND;
    } catch (ValidationFailedException _) {
      return Result.INVALID;
    }
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
