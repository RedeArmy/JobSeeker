package com.usac.jobseeker.ats.application.usecase.decideapplication;

import com.usac.jobseeker.ats.application.support.MovedApplication;

/**
 * El reclutador contrata o descarta (con motivo, D5) una postulación en proceso. Lanza {@code
 * ValidationFailedException} si descarta sin motivo, además de los errores de {@code
 * RecruiterMoves}.
 */
public interface DecideApplicationUseCase {
  MovedApplication execute(DecideApplicationCommand command);
}
