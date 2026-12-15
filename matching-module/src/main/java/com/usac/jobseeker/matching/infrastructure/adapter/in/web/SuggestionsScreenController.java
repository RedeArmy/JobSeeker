package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackCommand;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackUseCase;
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
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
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
 * Los candidatos sugeridos de una vacante propia, en la web (BR-MATCH-06; TDD de matching §13). Es
 * la misma superficie sensible que la API (amenaza T-N1): el control de acceso, la cuota y el
 * registro de lo visto son del caso de uso, y la ruta lleva su límite de tasa estricto.
 */
@Controller
public class SuggestionsScreenController {

  private static final int PAGE_SIZE = 20;

  // El resultado de «Solicitar contacto» (BR-VIS-12), que sirve `ats` y vuelve aquí.
  private static final java.util.Map<String, String> CONTACT_MESSAGES =
      java.util.Map.of(
          "sent", "Solicitud enviada. Si el candidato acepta, postula y lo verás en el pipeline.",
          "already", "Ese candidato ya tiene una invitación o ya postuló a esta vacante.",
          "gone", "Ese candidato ya no está disponible para contactar.",
          "quota", "Alcanzaste el máximo de contactos nuevos de las últimas 24 horas.",
          "unavailable_not_allowed",
              "Tu tipo de verificación no permite escribir a quien no está disponible.",
          "rated", "Gracias: guardamos tu valoración del puntaje.",
          "invited",
              "Invitación enviada: ese candidato ya puede ver y postular a la vacante aunque no"
                  + " cumpla las reglas.",
          "already_invited", "Ese candidato ya tenía una invitación directa vigente.",
          "not_published", "La vacante ya no está publicada: no se puede invitar.",
          "unrated", "Para decir que no fue útil, elige qué dimensión falla.");

  private final SuggestCandidatesForJobUseCase suggestCandidates;
  private final RecordMatchFeedbackUseCase feedback;
  private final SuggestedIdentities identities;
  private final int pageSize;

  public SuggestionsScreenController(
      SuggestCandidatesForJobUseCase suggestCandidates,
      RecordMatchFeedbackUseCase feedback,
      SuggestedIdentities identities,
      MatchingProperties properties) {
    this.identities = identities;
    this.suggestCandidates = suggestCandidates;
    this.feedback = feedback;
    this.pageSize = Math.min(PAGE_SIZE, properties.suggestions().maxPageSize());
  }

  @GetMapping("/app/jobs/{id}/suggestions")
  String suggestions(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "contact", required = false) String contact,
      Model model) {
    JobPostingId job = jobId(id);
    // `sub` ya es un UUID: lo comprobó el inicio de sesión.
    AccountId recruiter = new AccountId(UUID.fromString(principal.getName()));
    SuggestionsResult result =
        suggestCandidates.execute(new SuggestCandidatesForJobQuery(recruiter, job, pageSize));
    List<SuggestedCandidate> found = result.candidates();
    model.addAttribute("jobId", job.value());
    model.addAttribute("contactMessage", contact == null ? null : CONTACT_MESSAGES.get(contact));
    model.addAttribute("state", result.status().name());
    model.addAttribute("remaining", result.remainingQuota());
    model.addAttribute("preliminary", !result.calibrated());
    Map<UUID, CandidateIdentity> known = identities.of(recruiter, found);
    model.addAttribute(
        "candidates",
        IntStream.range(0, found.size())
            .mapToObj(i -> Card.of(i + 1, found.get(i), known.get(found.get(i).profile().value())))
            .toList());
    return "matching/suggestions";
  }

  // BR-MATCH-11: la valoración de un sugerido vuelve a la lista. Ver la lista otra vez no gasta
  // cuota: los perfiles ya vistos no cuentan de nuevo.
  @PostMapping("/app/jobs/{id}/suggestions/{profileId}/feedback")
  String rate(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("profileId") String profileId,
      @RequestParam(name = "verdict", required = false) String verdict,
      @RequestParam(name = "reason", required = false) String reason) {
    JobPostingId job = jobId(id);
    try {
      feedback.execute(
          new RecordMatchFeedbackCommand(
              new AccountId(UUID.fromString(principal.getName())),
              true,
              job.value(),
              jobId(profileId).value(),
              verdict,
              reason));
      return "redirect:/app/jobs/" + job.value() + "/suggestions?contact=rated";
    } catch (ValidationFailedException _) {
      return "redirect:/app/jobs/" + job.value() + "/suggestions?contact=unrated";
    }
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
   * La tarjeta de un sugerido: contexto profesional (REQ-C-07) y, con `talent-discovery-identity`,
   * su identidad; nunca foto ni contacto (BR-DISC-01).
   */
  record Card(
      String profileId,
      int rank,
      String headline,
      String country,
      String experience,
      String education,
      List<String> skills,
      String availability,
      ScoreView score,
      boolean invited,
      List<String> unmetRules,
      CandidateIdentity identity,
      boolean processedByCompany) {

    static Card of(int rank, SuggestedCandidate suggested, CandidateIdentity identity) {
      var card = suggested.card();
      return new Card(
          suggested.profile().value().toString(),
          rank,
          card.headline() == null ? "Perfil sin titular" : card.headline(),
          card.country(),
          BigDecimal.valueOf(card.yearsOfExperience()).stripTrailingZeros().toPlainString()
              + " años de experiencia",
          MatchingLabels.education(card.highestEducation()),
          card.topSkills(),
          MatchingLabels.availability(suggested.availability()),
          ScoreView.of(suggested.score(), false),
          suggested.eligibility().invited(),
          suggested.eligibility().unmetRules().stream()
              .map(MatchingLabels::eligibilityRule)
              .toList(),
          identity,
          suggested.processedByCompany());
    }
  }
}
