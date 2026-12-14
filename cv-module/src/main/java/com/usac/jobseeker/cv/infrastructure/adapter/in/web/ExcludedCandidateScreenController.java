package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.GetCandidateIdentitiesUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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

/**
 * La lista personal de candidatos excluidos del reclutador (ADR-0035 D6, D18). Con
 * `talent-discovery-identity` apagada el caso de uso responde `404`.
 */
@Controller
public class ExcludedCandidateScreenController {

  private static final String PATH = "/app/excluded-candidates";
  private static final String BACK = "redirect:/app/excluded-candidates";
  private static final String VIEW = "cv/excluded-candidates";
  private static final String CANDIDATES = "candidates";

  private final ManageRecruiterExclusionsUseCase exclusions;
  private final GetCandidateIdentitiesUseCase identities;

  public ExcludedCandidateScreenController(
      ManageRecruiterExclusionsUseCase exclusions, GetCandidateIdentitiesUseCase identities) {
    this.exclusions = exclusions;
    this.identities = identities;
  }

  record Row(UUID profileId, String name, LocalDate since) {}

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    List<RecruiterExclusion> found = exclusions.list(caller(principal));
    Map<UUID, CandidateIdentity> names =
        identities.execute(found.stream().map(RecruiterExclusion::candidateProfileId).toList());
    model.addAttribute(
        CANDIDATES,
        found.stream()
            .map(
                e -> {
                  CandidateIdentity who = names.get(e.candidateProfileId());
                  return new Row(
                      e.candidateProfileId(),
                      who == null ? "Perfil sin nombre" : who.fullName(),
                      LocalDate.ofInstant(e.createdAt(), ZoneOffset.UTC));
                })
            .toList());
    return VIEW;
  }

  @PostMapping(PATH)
  String exclude(Principal principal, @RequestParam("candidateProfileId") String profile) {
    exclusions.add(caller(principal), IdentifierRules.uuidOrNotFound(profile));
    return BACK;
  }

  @PostMapping(PATH + "/{id}/removal")
  String include(Principal principal, @PathVariable("id") String profile) {
    exclusions.remove(caller(principal), IdentifierRules.uuidOrNotFound(profile));
    return BACK;
  }

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String full(Model model) {
    model.addAttribute(CANDIDATES, List.of());
    model.addAttribute("message", "Tu lista está llena: quita a alguien antes de excluir a otro.");
    return VIEW;
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound(Model model) {
    model.addAttribute(CANDIDATES, List.of());
    model.addAttribute("message", "No encontramos ese perfil.");
    return VIEW;
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "cv/candidate-forbidden";
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }
}
