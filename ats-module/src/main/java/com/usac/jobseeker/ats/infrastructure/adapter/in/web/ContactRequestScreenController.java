package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactCommand;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactUseCase;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * El botón «Solicitar contacto» de la tarjeta de un sugerido (BR-VIS-12). Vuelve a la lista de
 * sugeridos con un mensaje; la pantalla de sugeridos es de `matching`, esta ruta es de `ats`.
 */
@Controller
public class ContactRequestScreenController {

  private final RequestCandidateContactUseCase request;

  public ContactRequestScreenController(RequestCandidateContactUseCase request) {
    this.request = request;
  }

  @PostMapping("/app/jobs/{id}/contact-requests")
  String send(
      Principal principal,
      @PathVariable("id") String job,
      @RequestParam(name = "candidateProfileId", required = false) String profile) {
    UUID jobId = IdentifierRules.uuidOrNotFound(job);
    try {
      request.execute(
          new RequestCandidateContactCommand(
              AccountId.fromSubject(principal.getName()),
              jobId,
              IdentifierRules.uuidOrNotFound(profile)));
      return backTo(jobId, "sent");
    } catch (InvalidStateException _) {
      // Ya enviada o ya en el proceso: se dice en la lista y no se repite.
      return backTo(jobId, "already");
    } catch (NotFoundException _) {
      return backTo(jobId, "gone");
    }
  }

  // Solo llega aquí una vacante con identificador inválido: no hay lista a la que volver.
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "ats/not-found";
  }

  @ExceptionHandler({ForbiddenCapabilityException.class, SuggestionsDeniedException.class})
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "ats/forbidden";
  }

  private static String backTo(UUID job, String contact) {
    return "redirect:/app/jobs/" + job + "/suggestions?contact=" + contact;
  }
}
