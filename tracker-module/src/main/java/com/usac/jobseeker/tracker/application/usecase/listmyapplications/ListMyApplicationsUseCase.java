package com.usac.jobseeker.tracker.application.usecase.listmyapplications;

/**
 * Una página de mis postulaciones, de la más reciente a la más antigua. Lanza {@code
 * ForbiddenCapabilityException} sin la capacidad de candidato.
 */
public interface ListMyApplicationsUseCase {
  MyApplicationsPage execute(ListMyApplicationsQuery query);
}
