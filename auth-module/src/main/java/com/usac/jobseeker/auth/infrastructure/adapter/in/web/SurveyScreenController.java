package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyCommand;
import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyUseCase;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateQuery;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateUseCase;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyCommand;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyUseCase;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La encuesta SUS y NPS (REQ-P-07). Un formulario normal: sin JavaScript propio, y si falta una
 * respuesta se vuelve a pintar con lo ya marcado.
 */
@Controller
public class SurveyScreenController {

  private static final String PATH = "/app/survey";
  private static final String VIEW = "auth/survey";

  private final GetSurveyStateUseCase state;
  private final SubmitSurveyUseCase submit;
  private final DismissSurveyUseCase dismiss;

  public SurveyScreenController(
      GetSurveyStateUseCase state, SubmitSurveyUseCase submit, DismissSurveyUseCase dismiss) {
    this.state = state;
    this.submit = submit;
    this.dismiss = dismiss;
  }

  /** Una afirmación y lo que se había marcado. */
  record Question(String name, String text, Integer answer) {}

  @GetMapping(PATH)
  String page(Principal principal, Model model) {
    model.addAttribute("state", stateOf(principal));
    questions(model, Map.of());
    return VIEW;
  }

  @PostMapping(PATH)
  String answer(
      Principal principal,
      @RequestParam Map<String, String> form,
      Model model,
      HttpServletResponse response) {
    List<Integer> answers =
        IntStream.rangeClosed(1, SurveyQuestions.SUS.size())
            .mapToObj(i -> number(form.get("q" + i)))
            .toList();
    try {
      submit.execute(new SubmitSurveyCommand(caller(principal), answers, number(form.get("nps"))));
    } catch (ValidationFailedException _) {
      response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
      model.addAttribute("state", stateOf(principal));
      model.addAttribute("error", "Responde todas las preguntas.");
      model.addAttribute("nps", number(form.get("nps")));
      questions(model, form);
      return VIEW;
    } catch (InvalidStateException _) {
      // Ya la contestó (otra pestaña) o todavía no toca: la página lo explica.
      return "redirect:" + PATH;
    }
    return "redirect:" + PATH;
  }

  @PostMapping(PATH + "/dismiss")
  String dismissInvitation(Principal principal) {
    dismiss.execute(new DismissSurveyCommand(caller(principal)));
    return "redirect:/app/home";
  }

  private String stateOf(Principal principal) {
    return state.execute(new GetSurveyStateQuery(caller(principal))).name();
  }

  private static void questions(Model model, Map<String, String> form) {
    model.addAttribute(
        "questions",
        IntStream.rangeClosed(1, SurveyQuestions.SUS.size())
            .mapToObj(
                i ->
                    new Question(
                        "q" + i, SurveyQuestions.SUS.get(i - 1), number(form.get("q" + i))))
            .toList());
  }

  // Lo que no es un número cuenta como sin contestar.
  private static Integer number(String raw) {
    if (raw == null) {
      return null;
    }
    try {
      return Integer.valueOf(raw.strip());
    } catch (NumberFormatException _) {
      return null;
    }
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
