package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationUseCase;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantedInvitation;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactCommand;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactUseCase;
import com.usac.jobseeker.common.domain.error.ContactDeniedException;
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
 * Los botones «Solicitar contacto» (BR-VIS-12) e «Invitar pese a las reglas» (BR-ELIG-09) de la
 * tarjeta de un sugerido. Vuelve a la lista de sugeridos con un mensaje; la pantalla de sugeridos
 * es de `matching`, esta ruta es de `ats`.
 */
@Controller
public class ContactRequestScreenController {

  private final RequestCandidateContactUseCase request;
  private final GrantDirectInvitationUseCase grant;

  public ContactRequestScreenController(
      RequestCandidateContactUseCase request, GrantDirectInvitationUseCase grant) {
    this.request = request;
    this.grant = grant;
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
    } catch (ContactDeniedException e) {
      return backTo(
          jobId,
          e.reason() == ContactDeniedException.Reason.QUOTA_EXCEEDED
              ? "quota"
              : "unavailable_not_allowed");
    }
  }

  // BR-ELIG-09: el botón «Invitar pese a las reglas» de la misma tarjeta.
  @PostMapping("/app/jobs/{id}/eligibility-invitations")
  String invite(
      Principal principal,
      @PathVariable("id") String job,
      @RequestParam(name = "candidateProfileId", required = false) String profile) {
    UUID jobId = IdentifierRules.uuidOrNotFound(job);
    try {
      GrantedInvitation granted =
          grant.execute(
              new GrantDirectInvitationCommand(
                  AccountId.fromSubject(principal.getName()),
                  jobId,
                  IdentifierRules.uuidOrNotFound(profile)));
      return backTo(jobId, granted.created() ? "invited" : "already_invited");
    } catch (InvalidStateException _) {
      // La vacante dejó de estar publicada entre la lista y el clic.
      return backTo(jobId, "not_published");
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
