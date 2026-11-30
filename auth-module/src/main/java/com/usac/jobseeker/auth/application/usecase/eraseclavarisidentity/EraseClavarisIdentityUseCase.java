package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

/**
 * Puerto de entrada interno: lo disparan el evento `account.anonymized` y el reintento programado.
 * Lanza {@link IdentityErasurePendingException} mientras la identidad no conste como borrada, para
 * que quien llama sepa que sigue pendiente.
 */
public interface EraseClavarisIdentityUseCase {

  void execute(EraseClavarisIdentityCommand command);
}
