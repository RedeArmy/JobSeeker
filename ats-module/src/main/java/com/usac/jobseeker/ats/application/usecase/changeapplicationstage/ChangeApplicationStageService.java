package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.application.support.SubstageStorePort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Tras moverla pide a
 * `matching` la foto del puntaje de esta etapa (TD-040), en la misma transacción: si falla, el
 * cambio de etapa tampoco queda.
 *
 * <p>REQ-R-01: el estado interno es una etiqueta del reclutador dentro de la columna. Cambiar de
 * columna siempre reemplaza la etiqueta (la anterior era de otra columna); pedir la misma columna
 * con un estado interno solo cambia la etiqueta, y ni mueve la postulación ni avisa al candidato,
 * que no ve los estados internos (BR-TRACK-03).
 */
public class ChangeApplicationStageService implements ChangeApplicationStageUseCase {

  private static final String USE_CASE = "change_application_stage";

  private final RecruiterMoves moves;
  private final ApplicationSnapshotPort snapshots;
  private final SubstageStorePort substages;
  private final Clock clock;

  public ChangeApplicationStageService(
      RecruiterMoves moves,
      ApplicationSnapshotPort snapshots,
      SubstageStorePort substages,
      Clock clock) {
    this.moves = Objects.requireNonNull(moves, "moves");
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
    this.substages = Objects.requireNonNull(substages, "substages");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public MovedApplication execute(ChangeApplicationStageCommand command) {
    Application current =
        moves.authorize(
            USE_CASE,
            command.recruiter(),
            command.applicationId(),
            command.expectedVersion(),
            jobStatus -> true);
    requireSubstageOf(current, command);
    if (current.stage() == command.stage()) {
      return relabel(current, command);
    }
    Application moved =
        moves.move(
            USE_CASE,
            command.recruiter(),
            command.applicationId(),
            command.expectedVersion(),
            jobStatus -> true,
            (application, changeId, now) ->
                application.changeStage(command.stage(), ChangeInitiator.RECRUITER, changeId, now));
    substages.assign(moved.id().value(), command.substageId(), clock.instant());
    snapshots.snapshotOnStageChange(moved.candidateAccountId(), moved.jobPostingId(), moved.id());
    moves.done(USE_CASE, "moved");
    return MovedApplication.of(moved);
  }

  // Misma columna: solo tiene sentido con un estado interno, y solo en una postulación en proceso.
  private MovedApplication relabel(Application current, ChangeApplicationStageCommand command) {
    if (command.substageId() == null || current.status() != ApplicationStatus.ACTIVE) {
      moves.done(USE_CASE, "invalid_transition");
      throw new InvalidTransitionException();
    }
    substages.assign(current.id().value(), command.substageId(), clock.instant());
    moves.done(USE_CASE, "relabeled");
    return MovedApplication.of(current);
  }

  // El estado debe ser de esta vacante y de la columna de destino; si no, el dato no es válido.
  private void requireSubstageOf(Application current, ChangeApplicationStageCommand command) {
    UUID wanted = command.substageId();
    if (wanted == null) {
      return;
    }
    boolean valid =
        substages
            .findById(wanted)
            .filter(s -> s.jobPostingId().equals(current.jobPostingId()))
            .filter(s -> s.stage() == command.stage())
            .isPresent();
    if (!valid) {
      moves.done(USE_CASE, "invalid");
      throw new ValidationFailedException(List.of(new FieldViolation("substageId", "INVALID")));
    }
  }
}
