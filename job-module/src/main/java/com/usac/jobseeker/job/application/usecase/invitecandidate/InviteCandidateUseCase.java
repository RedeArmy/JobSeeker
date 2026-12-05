package com.usac.jobseeker.job.application.usecase.invitecandidate;

/**
 * Puerto de entrada, interno: lo consume `ats`, que es quien sabe a quién puede invitar el
 * reclutador (un sugerido suyo). Aquí se decide si la vacante es suya y admite la invitación.
 */
public interface InviteCandidateUseCase {

  InvitedCandidate execute(InviteCandidateCommand command);
}
