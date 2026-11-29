package com.usac.jobseeker.ats.application.usecase.changeapplicationstage;

import com.usac.jobseeker.ats.application.support.MovedApplication;

/**
 * El reclutador mueve una postulación en proceso a otra columna, hacia delante o hacia atrás
 * (§3.1). Lanza {@code ForbiddenCapabilityException}, {@code NotFoundException} si no es de una
 * vacante propia, {@code InvalidTransitionException} si ya terminó o es la misma columna, y {@code
 * StaleStateException} si otro cambio llegó antes.
 */
public interface ChangeApplicationStageUseCase {
  MovedApplication execute(ChangeApplicationStageCommand command);
}
