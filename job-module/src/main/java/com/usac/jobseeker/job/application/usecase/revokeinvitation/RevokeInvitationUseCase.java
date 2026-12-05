package com.usac.jobseeker.job.application.usecase.revokeinvitation;

/** Puerto de entrada: revocar una invitación directa de una vacante propia. */
public interface RevokeInvitationUseCase {

  void execute(RevokeInvitationCommand command);
}
