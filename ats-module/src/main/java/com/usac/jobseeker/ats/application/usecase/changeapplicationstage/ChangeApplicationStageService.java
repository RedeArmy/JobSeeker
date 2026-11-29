package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import com.usac.jobseeker.ats.application.support.ApplicationSnapshotPort;
import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Tras moverla pide a
 * `matching` la foto del puntaje de esta etapa (TD-040), en la misma transacción: si falla, el
 * cambio de etapa tampoco queda.
 */
public class ChangeApplicationStageService implements ChangeApplicationStageUseCase {

  private static final String USE_CASE = "change_application_stage";

  private final RecruiterMoves moves;
  private final ApplicationSnapshotPort snapshots;

  public ChangeApplicationStageService(RecruiterMoves moves, ApplicationSnapshotPort snapshots) {
    this.moves = Objects.requireNonNull(moves, "moves");
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
  }

  @Override
  @Transactional
  public MovedApplication execute(ChangeApplicationStageCommand command) {
    Application moved =
        moves.move(
            USE_CASE,
            command.recruiter(),
            command.applicationId(),
            command.expectedVersion(),
            jobStatus -> true,
            (application, changeId, now) ->
                application.changeStage(command.stage(), ChangeInitiator.RECRUITER, changeId, now));
    snapshots.snapshotOnStageChange(moved.candidateAccountId(), moved.jobPostingId(), moved.id());
    moves.done(USE_CASE, "moved");
    return MovedApplication.of(moved);
  }
}
