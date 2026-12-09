package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsUseCase;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationUseCase;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsUseCase;
import java.security.Principal;
import java.util.Map;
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

/** Las invitaciones del candidato en la web (BR-VIS-10): ver la vacante, aceptar o rechazar. */
@Controller
public class InvitationScreenController {

  private static final String PATH = "/app/invitations";
  private static final String BACK = "redirect:/app/invitations";
  private static final Map<String, String> MESSAGES =
      Map.of(
          "declined", "Invitación rechazada.",
          "missing", "Para aceptar completa tu nombre, tu correo de contacto y sube tu CV.",
          "not_eligible",
              "No cumples los requisitos de elegibilidad de esa vacante; ábrela para ver cuáles.",
          "closed", "Esa vacante ya no recibe postulaciones.",
          "already", "Ya habías postulado a esa vacante.",
          "gone", "Esa invitación ya no está disponible.");

  private final ListMyInvitationsUseCase list;
  private final RespondInvitationUseCase respond;
  private final ListMyEligibilityInvitationsUseCase direct;

  public InvitationScreenController(
      ListMyInvitationsUseCase list,
      RespondInvitationUseCase respond,
      ListMyEligibilityInvitationsUseCase direct) {
    this.list = list;
    this.respond = respond;
    this.direct = direct;
  }

  @GetMapping(PATH)
  String show(
      Principal principal,
      @RequestParam(name = "message", required = false) String message,
      Model model) {
    model.addAttribute(
        "invitations",
        list.execute(AccountId.fromSubject(principal.getName())).stream()
            .map(
                i ->
                    new Row(
                        i.invitationId(),
                        i.jobPostingId(),
                        ApplicationLabels.day(i.createdAt()),
                        "SUGGESTION".equals(i.origin())))
            .toList());
    // BR-ELIG-09 y BR-VIS-08: las de `job` no se aceptan aquí; se postula desde la vacante.
    model.addAttribute(
        "directInvitations",
        direct
            .execute(
                new ListMyEligibilityInvitationsQuery(AccountId.fromSubject(principal.getName())))
            .stream()
            .map(
                i ->
                    new DirectRow(
                        i.jobPostingId(),
                        i.title(),
                        ApplicationLabels.day(i.invitedAt()),
                        i.acceptingApplications()))
            .toList());
    model.addAttribute("message", message == null ? null : MESSAGES.get(message));
    return "tracker/invitations";
  }

  /** Una invitación directa: la vacante, su título y si hoy recibe postulaciones. */
  record DirectRow(UUID jobPostingId, String title, String invitedOn, boolean accepting) {}

  @PostMapping(PATH + "/{id}/acceptance")
  String accept(Principal principal, @PathVariable("id") String id) {
    UUID invitation = IdentifierRules.uuidOrNotFound(id);
    try {
      var application =
          respond.execute(
              new RespondInvitationCommand(
                  AccountId.fromSubject(principal.getName()), invitation, true));
      return "redirect:/app/applications/" + application.orElseThrow();
    } catch (StaleStateException _) {
      // BR-APPQ-02: la vacante tiene preguntas; se responden antes de aceptar.
      return "redirect:/app/invitations/" + invitation + "/acceptance-form";
    }
  }

  @PostMapping(PATH + "/{id}/rejection")
  String reject(Principal principal, @PathVariable("id") String id) {
    respond.execute(
        new RespondInvitationCommand(
            AccountId.fromSubject(principal.getName()), IdentifierRules.uuidOrNotFound(id), false));
    return BACK + "?message=declined";
  }

  @ExceptionHandler(ApplicationRequirementsMissingException.class)
  String missing() {
    return BACK + "?message=missing";
  }

  // BR-ELIG-02: la re-invitación no salta las reglas; solo la invitación directa lo hace.
  @ExceptionHandler(ApplicationNotEligibleException.class)
  String notEligible() {
    return BACK + "?message=not_eligible";
  }

  @ExceptionHandler(InvalidStateException.class)
  String closed() {
    return BACK + "?message=closed";
  }

  @ExceptionHandler(ApplicationDeniedException.class)
  String already() {
    return BACK + "?message=already";
  }

  @ExceptionHandler(NotFoundException.class)
  String gone() {
    return BACK + "?message=gone";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "tracker/forbidden";
  }

  /** Una invitación en la pantalla. */
  record Row(UUID id, UUID jobPostingId, String sentOn, boolean fromSuggestions) {}
}
