package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileCommand;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileUseCase;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * El botón de la cola de denuncias que devuelve un perfil a los sugeridos (TD-089). Vuelve a la
 * cola de las atendidas tanto si lo devolvió como si ya estaba devuelto: dos operadores o un doble
 * clic no son un error. Para quien no es operador la ruta no existe (`404`).
 */
@Controller
public class ProfileRestorationScreenController {

  private final RestoreReportedProfileUseCase restoration;

  public ProfileRestorationScreenController(RestoreReportedProfileUseCase restore) {
    this.restoration = restore;
  }

  @PostMapping("/app/operator/profiles/{profileId}/restoration")
  String restore(Principal principal, @PathVariable("profileId") String profileId) {
    restoration.execute(
        new RestoreReportedProfileCommand(
            new AccountId(UUID.fromString(principal.getName())), uuid(profileId)));
    return "redirect:/app/operator/reports?status=ACTIONED";
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "cv/operator-not-found";
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
