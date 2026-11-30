package com.usac.jobseeker.job.application.usecase.assignorphanedposting;

/** Puerto de entrada: asignar una vacante sin gestor. */
public interface AssignOrphanedPostingUseCase {

  void execute(AssignOrphanedPostingCommand command);
}
