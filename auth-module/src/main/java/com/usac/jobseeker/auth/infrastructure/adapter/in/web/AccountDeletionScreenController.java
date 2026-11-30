package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.DeletionScheduled;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionUseCase;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La pantalla para eliminar la cuenta (tdd/account-lifecycle.md §5). Es un formulario normal, no
 * HTMX: tras la solicitud la cuenta queda suspendida y la sesión solo sirve para cerrarla, así que
 * la respuesta es una página completa con el botón de cerrar sesión (la única ruta que la cadena
 * deja pasar a una cuenta pendiente).
 */
@Controller
public class AccountDeletionScreenController {

  private static final String PATH = "/app/account/deletion";
  private static final DateTimeFormatter UTC_DAY =
      DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  private final RequestAccountDeletionUseCase request;

  public AccountDeletionScreenController(RequestAccountDeletionUseCase request) {
    this.request = request;
  }

  @GetMapping(PATH)
  String confirm() {
    return "auth/deletion";
  }

  @PostMapping(PATH)
  String requestDeletion(Principal principal, Model model) {
    // `sub` ya fue validado como UUID por el decodificador de la cadena.
    AccountId caller = new AccountId(UUID.fromString(principal.getName()));
    DeletionScheduled scheduled = request.execute(new RequestAccountDeletionCommand(caller));
    model.addAttribute("anonymizationDay", UTC_DAY.format(scheduled.scheduledAnonymizationAt()));
    return "auth/deletion-requested";
  }

  // Dos envíos a la vez: el segundo pierde. La cuenta ya está en eliminación, así que solo queda
  // cerrar la sesión.
  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  String alreadyRequested() {
    return "auth/deletion-requested";
  }
}
