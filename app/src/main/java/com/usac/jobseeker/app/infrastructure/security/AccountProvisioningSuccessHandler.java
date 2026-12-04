package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountCommand;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountResult;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.RecordAccountContactCommand;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.RecordAccountContactUseCase;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

/**
 * Al terminar el login OIDC crea la cuenta local si es la primera vez (ADR-0020, BR-ACCT-09),
 * cancela una eliminación pendiente (BR-DATA-04) y continúa hacia la página que el usuario pedía, o
 * `/app/home`.
 */
final class AccountProvisioningSuccessHandler
    extends SavedRequestAwareAuthenticationSuccessHandler {

  private static final Logger LOG =
      LoggerFactory.getLogger(AccountProvisioningSuccessHandler.class);

  private final ProvisionAccountUseCase provisionAccount;
  private final CancelAccountDeletionUseCase cancelDeletion;
  private final RecordAccountContactUseCase contacts;
  private final Clock clock;

  AccountProvisioningSuccessHandler(
      ProvisionAccountUseCase provisionAccount,
      CancelAccountDeletionUseCase cancelDeletion,
      RecordAccountContactUseCase recordContact,
      Clock clock) {
    this.provisionAccount = provisionAccount;
    this.cancelDeletion = cancelDeletion;
    this.contacts = recordContact;
    this.clock = clock;
    setDefaultTargetUrl("/app/home");
  }

  @Override
  public void onAuthenticationSuccess(
      HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException, ServletException {
    AccountId accountId;
    try {
      accountId = AccountId.fromSubject(authentication.getName());
    } catch (IllegalArgumentException _) {
      // Un `sub` que no es un UUID no puede ser de Clavaris: se corta la sesión recién creada.
      LOG.warn("event=login_rejected reason=subject_no_uuid");
      request.getSession().invalidate();
      ErrorEnvelope.write(
          request, response, 403, "IDENTITY_INVALID", "La identidad recibida no es válida.");
      return;
    }
    ProvisionAccountResult result =
        provisionAccount.execute(new ProvisionAccountCommand(accountId));
    LOG.info("event=login_succeeded accountId={} accountCreated={}", accountId, result.created());
    // D2 de tdd/account-lifecycle.md: solo este login interactivo cancela, y antes de que el
    // ActorFilter resuelva la cuenta en la siguiente petición. Vencido el plazo ya no cancela.
    if (result.deletionStatus() == DeletionStatus.PENDING_DELETION
        && cancelDeletion.execute(new CancelAccountDeletionCommand(accountId))) {
      request.getSession().setAttribute(AccountDeletionNotice.DELETION_CANCELLED, Boolean.TRUE);
    }
    recordContact(result, accountId, authentication);
    super.onAuthenticationSuccess(request, response, authentication);
  }

  // ADR-0022: la copia del correo se renueva en cada login. Una cuenta anonimizada no vuelve a
  // guardarlo (BR-DATA-05), y un fallo aquí no debe impedir entrar: el aviso por correo se
  // degrada, la sesión no.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private void recordContact(
      ProvisionAccountResult result, AccountId accountId, Authentication authentication) {
    if (result.deletionStatus() == DeletionStatus.ANONYMIZED
        || !(authentication.getPrincipal() instanceof OidcUser user)) {
      return;
    }
    Instant issued = user.getIdToken().getIssuedAt();
    Instant at = issued != null ? issued : clock.instant();
    try {
      contacts.execute(
          new RecordAccountContactCommand(
              accountId, user.getEmail(), Boolean.TRUE.equals(user.getEmailVerified()), at));
    } catch (RuntimeException e) {
      LOG.warn("event=account_contact_failed accountId={} reason={}", accountId, e.getClass());
    }
  }
}
