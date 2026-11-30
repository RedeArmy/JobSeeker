package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateUseCase;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.ListPastCandidatesUseCase;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La pantalla del reclutador para volver a invitar (BR-VIS-09 a 11): sus candidatos de procesos
 * anteriores con solo nombre y titular, y las vacantes de su empresa actual a las que puede
 * invitarlos. Formularios normales con POST-redirección-GET.
 */
@Controller
public class RecontactScreenController {

  private static final String PATH = "/app/recontact";
  private static final String BACK = "redirect:/app/recontact";
  private static final Map<String, String> MESSAGES =
      Map.of(
          "sent", "Invitación enviada. El candidato decide si la acepta.",
          "already", "Esa persona ya está en ese proceso o ya fue invitada.",
          "gone", "Esa persona o esa vacante ya no está disponible para invitar.");

  private final ListPastCandidatesUseCase past;
  private final InviteCandidateUseCase invite;
  private final RecontactScopePort scope;

  public RecontactScreenController(
      ListPastCandidatesUseCase past, InviteCandidateUseCase invite, RecontactScopePort scope) {
    this.past = past;
    this.invite = invite;
    this.scope = scope;
  }

  @GetMapping(PATH)
  String show(
      Principal principal,
      @RequestParam(name = "message", required = false) String message,
      Model model) {
    AccountId recruiter = caller(principal);
    model.addAttribute("candidates", past.execute(recruiter));
    model.addAttribute("postings", scope.invitablePostings(recruiter));
    model.addAttribute("message", message == null ? null : MESSAGES.get(message));
    return "ats/recontact";
  }

  @PostMapping(PATH)
  String send(
      Principal principal,
      @RequestParam(name = "candidateAccountId", required = false) String candidate,
      @RequestParam(name = "jobPostingId", required = false) String job) {
    invite.execute(
        new InviteCandidateCommand(caller(principal), new AccountId(uuid(candidate)), uuid(job)));
    return BACK + "?message=sent";
  }

  @ExceptionHandler(InvalidStateException.class)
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
    return "ats/forbidden";
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw == null ? "" : raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
