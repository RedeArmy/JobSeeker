package com.usac.jobseeker.ats.application.usecase.decideapplication;

import com.usac.jobseeker.ats.application.support.MovedApplication;
import com.usac.jobseeker.ats.application.support.RecruiterMoves;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El motivo de un descarte es
 * interno: queda en la postulación y en el historial, y el candidato ve «No continúa»
 * (BR-TRACK-03).
 */
public class DecideApplicationService implements DecideApplicationUseCase {

  private static final String USE_CASE = "decide_application";

  private final RecruiterMoves moves;

  public DecideApplicationService(RecruiterMoves moves) {
    this.moves = Objects.requireNonNull(moves, "moves");
  }

  @Override
  @Transactional
  public MovedApplication execute(DecideApplicationCommand command) {
    Application decided =
        moves.move(
            USE_CASE,
            command.recruiter(),
            command.applicationId(),
            command.expectedVersion(),
            jobStatus -> true,
            (application, changeId, now) ->
                command.decision() == DecideApplicationCommand.Decision.HIRED
                    ? application.hire(ChangeInitiator.RECRUITER, changeId, now)
                    : application.reject(
                        command.reason(), ChangeInitiator.RECRUITER, changeId, now));
    moves.done(
        USE_CASE,
        command.decision() == DecideApplicationCommand.Decision.HIRED ? "hired" : "rejected");
    return MovedApplication.of(decided);
  }
}
