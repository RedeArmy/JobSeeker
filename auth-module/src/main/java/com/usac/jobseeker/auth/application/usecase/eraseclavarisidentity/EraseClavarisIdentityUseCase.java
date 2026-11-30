package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

/**
 * Puerto de entrada interno, lo dispara el evento `account.anonymized`. Lanza {@link
 * IdentityErasurePendingException} mientras la identidad no conste como borrada, para que la
 * bandeja reintente.
 */
public interface EraseClavarisIdentityUseCase {

  void execute(EraseClavarisIdentityCommand command);
}
