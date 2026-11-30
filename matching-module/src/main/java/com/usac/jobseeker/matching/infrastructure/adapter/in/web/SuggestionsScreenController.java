package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestCandidatesForJobQuery;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestCandidatesForJobUseCase;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestedCandidate;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestionsResult;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.infrastructure.config.MatchingProperties;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Los candidatos sugeridos de una vacante propia, en la web (BR-MATCH-06; TDD de matching §13). Es
 * la misma superficie sensible que la API (amenaza T-N1): el control de acceso, la cuota y el
 * registro de lo visto son del caso de uso, y la ruta lleva su límite de tasa estricto.
 */
@Controller
public class SuggestionsScreenController {

  private static final int PAGE_SIZE = 20;

  private final SuggestCandidatesForJobUseCase suggestCandidates;
  private final int pageSize;

  public SuggestionsScreenController(
      SuggestCandidatesForJobUseCase suggestCandidates, MatchingProperties properties) {
    this.suggestCandidates = suggestCandidates;
    this.pageSize = Math.min(PAGE_SIZE, properties.suggestions().maxPageSize());
  }

  @GetMapping("/app/jobs/{id}/suggestions")
  String suggestions(Principal principal, @PathVariable("id") String id, Model model) {
    JobPostingId job = jobId(id);
    // `sub` ya es un UUID: lo comprobó el inicio de sesión.
    AccountId recruiter = new AccountId(UUID.fromString(principal.getName()));
    SuggestionsResult result =
        suggestCandidates.execute(new SuggestCandidatesForJobQuery(recruiter, job, pageSize));
    List<SuggestedCandidate> found = result.candidates();
    model.addAttribute("jobId", job.value());
    model.addAttribute("state", result.status().name());
    model.addAttribute("remaining", result.remainingQuota());
    model.addAttribute("preliminary", !result.calibrated());
    model.addAttribute(
        "candidates",
        IntStream.range(0, found.size()).mapToObj(i -> Card.of(i + 1, found.get(i))).toList());
    return "matching/suggestions";
  }

  @ExceptionHandler(SuggestionsDeniedException.class)
  String denied(SuggestionsDeniedException e, Model model, HttpServletResponse response) {
    boolean quota = e.reason() == SuggestionsDeniedException.Reason.QUOTA_EXCEEDED;
    response.setStatus(quota ? HttpStatus.TOO_MANY_REQUESTS.value() : HttpStatus.FORBIDDEN.value());
    model.addAttribute("reason", e.reason().name());
    return "matching/denied";
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notPublished() {
    return "matching/not-published";
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "matching/not-found";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "matching/forbidden";
  }

  private static JobPostingId jobId(String raw) {
    try {
      return new JobPostingId(UUID.fromString(raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  /**
   * La tarjeta enmascarada (REQ-C-07): solo contexto profesional, sin nombre, contacto ni
   * identificadores.
   */
  record Card(
      int rank,
      String headline,
      String country,
      String experience,
      String education,
      List<String> skills,
      String availability,
      ScoreView score) {

    static Card of(int rank, SuggestedCandidate suggested) {
      var card = suggested.card();
      return new Card(
          rank,
          card.headline() == null ? "Perfil sin titular" : card.headline(),
          card.country(),
          BigDecimal.valueOf(card.yearsOfExperience()).stripTrailingZeros().toPlainString()
              + " años de experiencia",
          MatchingLabels.education(card.highestEducation()),
          card.topSkills(),
          MatchingLabels.availability(suggested.availability()),
          ScoreView.of(suggested.score(), false));
    }
  }
}
