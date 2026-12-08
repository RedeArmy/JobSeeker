package com.usac.jobseeker.job.application.usecase.relinkjobrequirements;

/**
 * Vuelve a enlazar los requisitos de habilidad guardados tras importar la taxonomía
 * (`tdd/job-module.md` §10.8). Una tanda por llamada, en su propia transacción.
 */
public interface RelinkJobRequirementsUseCase {

  RelinkedRequirements execute(RelinkJobRequirementsCommand command);
}
