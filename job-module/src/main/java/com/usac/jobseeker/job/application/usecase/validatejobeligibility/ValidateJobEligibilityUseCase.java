package com.usac.jobseeker.job.application.usecase.validatejobeligibility;

/**
 * Puerto de entrada, interno: las reglas activas de una vacante que un candidato incumple
 * (BR-ELIG-02, BR-ELIG-03). Lo consume `ats` al postular y la pantalla de la vacante para decirle
 * al candidato qué le falta. Una vacante inexistente no tiene reglas: su ausencia la responde la
 * puerta de postular (`getapplicationgate`), no este caso de uso.
 */
public interface ValidateJobEligibilityUseCase {

  JobEligibilityResult execute(ValidateJobEligibilityQuery query);
}
