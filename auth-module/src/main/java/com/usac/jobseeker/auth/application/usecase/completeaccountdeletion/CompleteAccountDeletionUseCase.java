package com.usac.jobseeker.auth.application.usecase.completeaccountdeletion;

/**
 * Puerto de entrada interno: marca la cuenta como anonimizada. Devuelve `false` si ya no estaba
 * pendiente con el plazo vencido (se canceló, o otra pasada ya la cerró): entonces quien llama no
 * debe anonimizar nada.
 */
public interface CompleteAccountDeletionUseCase {

  boolean execute(CompleteAccountDeletionCommand command);
}
