package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.explainscore.ExplainScoreQuery;
import com.usac.jobseeker.matching.application.usecase.explainscore.ExplainScoreResult;
import com.usac.jobseeker.matching.application.usecase.explainscore.ExplainScoreUseCase;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackCommand;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackUseCase;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La compatibilidad del candidato con una vacante, en la web (BR-VIS-01; TDD de matching §13). La
 * ficha es de `job`, que no depende de `matching`: pide este fragmento con HTMX. El candidato sale
 * de la sesión, nunca de la ruta.
 */
@Controller
public class ScoreScreenController {

  private static final String PAGE = "matching/score";
  private static final String PANEL = "matching/score :: panel";
  private static final String STATE = "state";

  private static final java.util.Map<String, String> FEEDBACK_MESSAGES =
      java.util.Map.of(
          "saved", "Gracias: guardamos tu valoración del puntaje.",
          "incomplete", "Para decir que no fue útil, elige qué dimensión falla.");

  private final ExplainScoreUseCase explainScore;
  private final RecordMatchFeedbackUseCase feedback;

  public ScoreScreenController(
      ExplainScoreUseCase explainScore, RecordMatchFeedbackUseCase feedback) {
    this.explainScore = explainScore;
    this.feedback = feedback;
  }

  // BR-MATCH-11: el candidato valora su propio puntaje y vuelve a verlo con el resultado.
  @PostMapping("/app/jobs/{id}/score/feedback")
  String rate(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "verdict", required = false) String verdict,
      @RequestParam(name = "reason", required = false) String reason) {
    JobPostingId job = jobId(id);
    try {
      feedback.execute(
          new RecordMatchFeedbackCommand(
              caller(principal), false, job.value(), null, verdict, reason));
      return "redirect:/app/jobs/" + job.value() + "/score?feedback=saved";
    } catch (ValidationFailedException _) {
      return "redirect:/app/jobs/" + job.value() + "/score?feedback=incomplete";
    }
  }

  @GetMapping("/app/jobs/{id}/score")
  String score(
      Principal principal,
      @PathVariable("id") String id,
      @RequestHeader(name = "HX-Request", required = false) String htmx,
      @RequestParam(name = "feedback", required = false) String rated,
      Model model) {
    boolean fragment = htmx != null;
    model.addAttribute("jobId", id);
    model.addAttribute("feedbackMessage", FEEDBACK_MESSAGES.get(rated == null ? "" : rated));
    try {
      fill(model, principal, id);
    } catch (ForbiddenCapabilityException | NotFoundException e) {
      // La ficha no reemplaza el hueco con una respuesta de error: para quien no tiene puntaje que
      // ver, se vacía con un 200. En la página completa el error se conserva.
      if (fragment) {
        return PANEL;
      }
      throw e;
    } catch (InvalidStateException _) {
      // La vacante ya se comprobó visible: lo que falta es un perfil de candidato que puntuar.
      model.addAttribute(STATE, "NO_PROFILE");
    }
    return fragment ? PANEL : PAGE;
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

  private void fill(Model model, Principal principal, String id) {
    ExplainScoreResult result =
        explainScore.execute(new ExplainScoreQuery(caller(principal), jobId(id)));
    model.addAttribute(STATE, result.status().name());
    model.addAttribute("updating", result.updating());
    if (result.score() != null) {
      model.addAttribute("score", ScoreView.of(result.score(), true));
    }
  }

  // `sub` ya es un UUID: lo comprobó el inicio de sesión.
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  // Un identificador que no es un UUID no puede ser de una vacante.
  private static JobPostingId jobId(String raw) {
    try {
      return new JobPostingId(UUID.fromString(raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
