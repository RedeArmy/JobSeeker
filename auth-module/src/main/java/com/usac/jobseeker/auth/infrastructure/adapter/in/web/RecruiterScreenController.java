package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityCommand;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationQuery;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.GetRecruiterVerificationUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Activar la capacidad de reclutador desde la web (BR-ACCT-09) y ver en qué estado de verificación
 * está. Un formulario normal: tras activarla se vuelve a pintar la misma página.
 */
@Controller
public class RecruiterScreenController {

  private static final String PATH = "/app/account/recruiter";

  private final EnableRecruiterCapabilityUseCase enable;
  private final GetRecruiterVerificationUseCase verification;

  public RecruiterScreenController(
      EnableRecruiterCapabilityUseCase enable, GetRecruiterVerificationUseCase verification) {
    this.enable = enable;
    this.verification = verification;
  }

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    // Vacío: la cuenta todavía no es reclutadora.
    model.addAttribute(
        "verification",
        verification
            .execute(new GetRecruiterVerificationQuery(caller(principal)))
            .map(Enum::name)
            .orElse(null));
    return "auth/recruiter";
  }

  @PostMapping(PATH)
  String activate(Principal principal) {
    enable.execute(new EnableRecruiterCapabilityCommand(caller(principal)));
    return "redirect:" + PATH;
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
