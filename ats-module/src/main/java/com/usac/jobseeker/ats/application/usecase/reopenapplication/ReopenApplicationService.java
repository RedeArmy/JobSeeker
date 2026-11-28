package com.usac.jobseeker.ats.application.usecase.reopenapplication;

import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo mientras la vacante no
 * esté archivada ni eliminada (BR-TRACK-04): una eliminada ya no existe para el reclutador y una
 * archivada no vuelve a abrir su proceso. El motivo del descarte se quita de la postulación pero
 * queda en el historial (D5).
 */
public class ReopenApplicationService implements ReopenApplicationUseCase {

  private static final String USE_CASE = "reopen_application";
  private static final String ARCHIVED = "ARCHIVED";

  private final RecruiterMoves moves;

  public ReopenApplicationService(RecruiterMoves moves) {
    this.moves = Objects.requireNonNull(moves, "moves");
  }

  @Override
  @Transactional
  public MovedApplication execute(ReopenApplicationCommand command) {
    Application reopened =
        moves.move(
            USE_CASE,
            command.recruiter(),
            command.applicationId(),
            command.expectedVersion(),
            jobStatus -> !ARCHIVED.equals(jobStatus),
            (application, changeId, now) ->
                application.reopen(ChangeInitiator.RECRUITER, changeId, now));
    moves.done(USE_CASE, "reopened");
    return MovedApplication.of(reopened);
  }
}
