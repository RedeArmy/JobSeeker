package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.CompanyHistory;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesUseCase;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Las pantallas de guardados e historial de la empresa, con los mismos casos de uso que la API. */
@Controller
public class SavedCandidateScreenController {

  private static final String PATH = "/app/saved-candidates";
  private static final String BACK = "redirect:/app/saved-candidates";
  private static final Map<String, String> MESSAGES =
      Map.of(
          "saved", "Candidato guardado.",
          "removed", "Candidato quitado de la lista.",
          "full", "Tu lista está llena: quita alguno antes de guardar más.");

  private final ManageSavedCandidatesUseCase saved;
  private final GetCompanyHistoryUseCase companyHistory;

  public SavedCandidateScreenController(
      ManageSavedCandidatesUseCase saved, GetCompanyHistoryUseCase companyHistory) {
    this.saved = saved;
    this.companyHistory = companyHistory;
  }

  @GetMapping(PATH)
  String list(
      Principal principal,
      @RequestParam(name = "message", required = false) String message,
      Model model) {
    model.addAttribute("candidates", saved.list(caller(principal)));
    model.addAttribute("message", message == null ? null : MESSAGES.get(message));
    return "ats/saved-candidates";
  }

  @PostMapping(PATH)
  String save(
      Principal principal,
      @RequestParam(name = "jobPostingId", required = false) String job,
      @RequestParam(name = "candidateProfileId", required = false) String profile,
      @RequestParam(name = "applicationId", required = false) String application) {
    AccountId recruiter = caller(principal);
    if (application != null) {
      saved.saveApplicant(recruiter, IdentifierRules.uuidOrNotFound(application));
    } else {
      saved.saveSuggested(
          recruiter, IdentifierRules.uuidOrNotFound(job), IdentifierRules.uuidOrNotFound(profile));
    }
    return BACK + "?message=saved";
  }

  @PostMapping(PATH + "/{id}/removal")
  String remove(Principal principal, @PathVariable("id") String id) {
    saved.remove(caller(principal), IdentifierRules.uuidOrNotFound(id));
    return BACK + "?message=removed";
  }

  @GetMapping("/app/company-history")
  String history(
      Principal principal,
      @RequestParam(name = "jobPostingId", required = false) String job,
      @RequestParam(name = "candidateProfileId", required = false) String profile,
      @RequestParam(name = "savedId", required = false) String savedId,
      @RequestParam(name = "applicationId", required = false) String application,
      Model model) {
    AccountId recruiter = caller(principal);
    var found = historyFor(recruiter, savedId, application, job, profile);
    model.addAttribute("history", found);
    return "ats/company-history";
  }

  // Se llega desde un guardado, desde una postulación propia o desde un sugerido, en ese orden.
  private CompanyHistory historyFor(
      AccountId recruiter, String savedId, String application, String job, String profile) {
    if (savedId != null) {
      return companyHistory.ofSaved(recruiter, IdentifierRules.uuidOrNotFound(savedId));
    }
    if (application != null) {
      return companyHistory.ofApplicant(recruiter, IdentifierRules.uuidOrNotFound(application));
    }
    return companyHistory.ofSuggested(
        recruiter, IdentifierRules.uuidOrNotFound(job), IdentifierRules.uuidOrNotFound(profile));
  }

  @ExceptionHandler(ValidationFailedException.class)
  String full() {
    return BACK + "?message=full";
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "ats/not-found";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "ats/forbidden";
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }
}
