package com.usac.jobseeker.app.infrastructure.adapter.in.web;

import com.usac.jobseeker.app.infrastructure.features.FeatureFlagAdministration;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La pantalla de banderas para un operador (ADR-0033). Formularios normales con CSRF; tras cada
 * cambio se vuelve a pintar la lista. Mínima: la interfaz se rehace después de la Ola 3.
 */
@Controller
class FeatureFlagScreenController {

  private static final String PATH = "/app/operator/feature-flags";
  private static final String BACK = "redirect:" + PATH;

  private final FeatureFlagAdministration administration;

  FeatureFlagScreenController(FeatureFlagAdministration administration) {
    this.administration = administration;
  }

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    model.addAttribute("flags", administration.list(caller(principal)));
    return "app/feature-flags";
  }

  @PostMapping(PATH + "/{name}/state")
  String changeState(Principal principal, @PathVariable String name, @RequestParam String state) {
    administration.changeState(caller(principal), name, state);
    return BACK;
  }

  @PostMapping(PATH + "/{name}/accounts")
  String addPilot(Principal principal, @PathVariable String name, @RequestParam UUID accountId) {
    administration.addPilotAccount(caller(principal), name, accountId);
    return BACK;
  }

  @PostMapping(PATH + "/{name}/accounts/{accountId}/delete")
  String removePilot(Principal principal, @PathVariable String name, @PathVariable UUID accountId) {
    administration.removePilotAccount(caller(principal), name, accountId);
    return BACK;
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "app/feature-flags-not-found";
  }

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  String invalid() {
    return "app/feature-flags-invalid";
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
