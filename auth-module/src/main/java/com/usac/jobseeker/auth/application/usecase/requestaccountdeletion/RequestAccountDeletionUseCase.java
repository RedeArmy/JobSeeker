package com.usac.jobseeker.auth.application.usecase.requestaccountdeletion;

/** Puerto de entrada: pedir la eliminación de la propia cuenta. */
public interface RequestAccountDeletionUseCase {

  DeletionScheduled execute(RequestAccountDeletionCommand command);
}
