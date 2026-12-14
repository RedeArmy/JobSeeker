package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.ConfirmExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalUseCase;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;
import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Confirmar o descartar la experiencia propuesta al contratar (ADR-0035 D13 y D42). */
@Controller
public class ExperienceProposalScreenController {

  private static final String PATH = "/app/experience-proposals";
  private static final String BACK = "redirect:/app/experience-proposals";
  private static final String VIEW = "cv/experience-proposals";
  private static final String ENDED = "ended_";

  private final DecideExperienceProposalUseCase proposals;

  public ExperienceProposalScreenController(DecideExperienceProposalUseCase proposals) {
    this.proposals = proposals;
  }

  record Form(
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      String clientCompany,
      EmploymentTerm term,
      PositionSchedule schedule,
      PositionRelationship relationship) {}

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    fill(model, caller(principal));
    return VIEW;
  }

  @PostMapping(PATH + "/{id}/confirmation")
  String confirm(
      Principal principal,
      @PathVariable("id") String id,
      @ModelAttribute Form f,
      @RequestParam Map<String, String> fields) {
    proposals.confirm(
        new ConfirmExperienceCommand(
            caller(principal),
            IdentifierRules.uuidOrNotFound(id),
            f.company(),
            f.title(),
            f.startDate(),
            f.endDate(),
            f.description(),
            f.clientCompany(),
            f.term(),
            new PositionDetails(f.schedule(), f.relationship()),
            endedIn(fields)));
    return BACK + "?confirmed";
  }

  @PostMapping(PATH + "/{id}/dismissal")
  String dismiss(Principal principal, @PathVariable("id") String id) {
    proposals.dismiss(caller(principal), IdentifierRules.uuidOrNotFound(id));
    return BACK;
  }

  // Cada puesto activo trae su campo `ended_<id>`: vacío es «sigo ahí».
  private static Map<UUID, LocalDate> endedIn(Map<String, String> fields) {
    Map<UUID, LocalDate> ended = new HashMap<>();
    fields.forEach(
        (name, value) -> {
          if (name.startsWith(ENDED) && !value.isBlank()) {
            try {
              ended.put(
                  IdentifierRules.uuidOrNotFound(name.substring(ENDED.length())),
                  LocalDate.parse(value));
            } catch (DateTimeParseException invalid) {
              throw new NotFoundException();
            }
          }
        });
    return ended;
  }

  private void fill(Model model, AccountId account) {
    var view = proposals.pending(account);
    model.addAttribute("proposals", view.proposals());
    model.addAttribute("active", view.active());
    model.addAttribute("terms", EmploymentTerm.values());
    model.addAttribute("schedules", PositionSchedule.values());
    model.addAttribute("relationships", PositionRelationship.values());
  }

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(Principal principal, ValidationFailedException failure, Model model) {
    fill(model, caller(principal));
    model.addAttribute("errors", ProfileMessages.describe(failure.violations()));
    return VIEW;
  }

  @ExceptionHandler({NotFoundException.class, StaleStateException.class})
  @ResponseStatus(HttpStatus.CONFLICT)
  String gone(Principal principal, Model model) {
    fill(model, caller(principal));
    model.addAttribute("errors", List.of("Algo cambió mientras contestabas: revisa y repite."));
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
