package com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion;

/**
 * Puerto de entrada: cancelar la eliminación al volver a iniciar sesión (BR-DATA-04). Devuelve si
 * había una eliminación pendiente y se canceló.
 */
public interface CancelAccountDeletionUseCase {

  boolean execute(CancelAccountDeletionCommand command);
}
