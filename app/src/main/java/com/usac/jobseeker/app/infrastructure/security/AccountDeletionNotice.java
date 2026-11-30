package com.usac.jobseeker.app.infrastructure.security;

/**
 * El atributo de sesión con que el login avisa al inicio de que canceló una eliminación pendiente
 * (BR-DATA-04): lo escribe el manejador del login y lo consume la página de inicio una sola vez.
 */
public final class AccountDeletionNotice {

  public static final String DELETION_CANCELLED = "jobseeker.accountDeletionCancelled";

  private AccountDeletionNotice() {}
}
