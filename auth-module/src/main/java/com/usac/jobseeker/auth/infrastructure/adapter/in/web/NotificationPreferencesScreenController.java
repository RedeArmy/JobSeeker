package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesQuery;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesUseCase;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.NotificationPreference;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceCommand;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Las preferencias de correo desde la web (ADR-0022, decisión 7). Un formulario normal con una
 * casilla por categoría: lo marcado queda activo y lo demás, apagado; después se vuelve a pintar la
 * misma página.
 */
@Controller
public class NotificationPreferencesScreenController {

  private static final String PATH = "/app/account/notifications";

  private final GetNotificationPreferencesUseCase get;
  private final SetNotificationPreferenceUseCase set;

  public NotificationPreferencesScreenController(
      GetNotificationPreferencesUseCase get, SetNotificationPreferenceUseCase set) {
    this.get = get;
    this.set = set;
  }

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    model.addAttribute(
        "preferences", get.execute(new GetNotificationPreferencesQuery(caller(principal))));
    return "auth/notifications";
  }

  @PostMapping(PATH)
  String save(Principal principal, @RequestParam(name = "on", required = false) List<String> on) {
    AccountId account = caller(principal);
    Set<String> chosen = on == null ? Set.of() : Set.copyOf(on);
    // Se recorren las categorías conocidas, no lo recibido: un valor inventado no se interpreta.
    for (NotificationPreference preference :
        get.execute(new GetNotificationPreferencesQuery(account))) {
      set.execute(
          new SetNotificationPreferenceCommand(
              account, preference.category(), chosen.contains(preference.category())));
    }
    return "redirect:" + PATH;
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
