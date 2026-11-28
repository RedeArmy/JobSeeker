package com.usac.jobseeker.ats.application.usecase.reopenapplication;

import com.usac.jobseeker.ats.application.support.MovedApplication;

/**
 * El reclutador reabre una postulación descartada, que vuelve a la columna que tenía (D3,
 * BR-TRACK-04). Lanza {@code InvalidStateException} si la vacante está archivada, {@code
 * InvalidTransitionException} si la postulación no está descartada, además de los errores de {@code
 * RecruiterMoves}.
 */
public interface ReopenApplicationUseCase {
  MovedApplication execute(ReopenApplicationCommand command);
}
