package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsCommand;
import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsUseCase;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceQuery;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceUseCase;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * La pantalla de aceptación de los documentos legales (TD-052). La cadena lleva aquí a toda cuenta
 * a la que le falta aceptar algo; los textos se leen donde se publicaron (`url`), nunca desde este
 * repositorio. Formulario normal con patrón POST-redirección-GET, no HTMX.
 */
@Controller
public class LegalAcceptanceScreenController {

  private static final String PATH = "/app/legal/acceptance";
  private static final String VIEW = "auth/legal-acceptance";
  private static final String HOME = "redirect:/app/home";

  private final CheckLegalAcceptanceUseCase check;
  private final AcceptLegalDocumentsUseCase acceptance;

  public LegalAcceptanceScreenController(
      CheckLegalAcceptanceUseCase check, AcceptLegalDocumentsUseCase accept) {
    this.check = check;
    this.acceptance = accept;
  }

  @GetMapping(PATH)
  String show(Principal principal, Model model) {
    List<LegalDocument> pending = check.execute(new CheckLegalAcceptanceQuery(caller(principal)));
    if (pending.isEmpty()) {
      return HOME;
    }
    model.addAttribute("documents", pending.stream().map(Shown::of).toList());
    return VIEW;
  }

  @PostMapping(PATH)
  String accept(
      Principal principal,
      @RequestParam(name = "document", required = false) List<String> documents,
      @RequestParam(name = "agree", required = false) String agree,
      Model model) {
    AccountId account = caller(principal);
    if (!"yes".equals(agree)) {
      model.addAttribute("error", "Para continuar marca que leíste y aceptas los documentos.");
      return show(principal, model);
    }
    try {
      acceptance.execute(new AcceptLegalDocumentsCommand(account, parse(documents)));
    } catch (StaleStateException _) {
      // Se publicó otra versión mientras se leía: se vuelve a mostrar lo vigente.
      model.addAttribute(
          "error", "Los documentos cambiaron mientras los leías. Revísalos de nuevo.");
      return show(principal, model);
    }
    return HOME;
  }

  // Cada documento llega como `TERMS@2026-12-01`: el tipo y la versión que se mostraron.
  private static List<AcceptLegalDocumentsCommand.Shown> parse(List<String> raw) {
    List<AcceptLegalDocumentsCommand.Shown> shown = new ArrayList<>();
    for (String value : raw == null ? List.<String>of() : raw) {
      int at = value.indexOf('@');
      if (at <= 0) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      }
      try {
        shown.add(
            new AcceptLegalDocumentsCommand.Shown(
                LegalDocument.Kind.valueOf(value.substring(0, at).toUpperCase(Locale.ROOT)),
                value.substring(at + 1)));
      } catch (IllegalArgumentException _) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      }
    }
    return shown;
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  /** Un documento listo para la plantilla. */
  record Shown(String title, String version, String url, String value) {

    static Shown of(LegalDocument d) {
      return new Shown(
          d.kind() == LegalDocument.Kind.TERMS
              ? "Términos y condiciones"
              : "Política de privacidad",
          d.version(),
          d.url(),
          d.kind().name() + "@" + d.version());
    }
  }
}
