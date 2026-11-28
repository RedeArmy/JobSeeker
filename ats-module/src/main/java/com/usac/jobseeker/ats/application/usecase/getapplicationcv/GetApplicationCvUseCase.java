package com.usac.jobseeker.ats.application.usecase.getapplicationcv;

import java.net.URI;

/**
 * La URL firmada del CV **con que se postuló** (ADR-0021 §3 y §5). Lanza {@code
 * ForbiddenCapabilityException}, {@code NotFoundException} si la postulación no es de una vacante
 * propia, y {@code GoneException} si el titular eliminó su cuenta (BR-DATA-05).
 */
public interface GetApplicationCvUseCase {
  URI execute(GetApplicationCvQuery query);
}
