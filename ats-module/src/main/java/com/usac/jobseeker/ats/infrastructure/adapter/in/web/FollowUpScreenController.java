package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsUseCase;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpService;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpUseCase;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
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
 * La sección de solicitudes de información del detalle de una postulación (BR-FUP-01 a 05). Va en
 * su propio controlador para que sus errores no se expliquen con los textos del pipeline; la página
 * la carga con `hx-get`. Pedir nunca mueve la postulación (BR-FUP-05).
 */
@Controller
public class FollowUpScreenController {

  private static final String BASE = "/app/pipeline/applications/{id}/follow-ups";
  private static final String SECTION = "ats/follow-ups :: section";
  private static final String ERRORS = "ats/follow-ups :: errors";

  /** Cuántas preguntas ofrece el formulario; la API admite hasta diez. */
  static final int FORM_ROWS = 3;

  static final Map<String, String> TYPES =
      Map.of(
          "TEXT", "Texto",
          "YES_NO", "Sí o no",
          "NUMBER", "Número",
          "SINGLE_CHOICE", "Una opción",
          "MULTIPLE_CHOICE", "Varias opciones",
          "FILE_UPLOAD", "Archivo");

  private final RequestFollowUpUseCase request;
  private final ListFollowUpsUseCase list;

  public FollowUpScreenController(RequestFollowUpUseCase request, ListFollowUpsUseCase list) {
    this.request = request;
    this.list = list;
  }

  /** Una solicitud como se muestra: cada pregunta con su respuesta legible. */
  public record Shown(String status, String askedOn, String answeredOn, List<Line> lines) {}

  public record Line(String prompt, String answer, UUID file) {

    public Line(String prompt, String answer) {
      this(prompt, answer, null);
    }
  }

  @GetMapping(BASE)
  String followUps(Principal principal, @PathVariable("id") String id, Model model) {
    fill(model, caller(principal), uuidOrNotFound(id));
    return SECTION;
  }

  @PostMapping(BASE)
  String requestFollowUp(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "prompt", required = false) List<String> prompts,
      @RequestParam(name = "type", required = false) List<String> types,
      @RequestParam(name = "options", required = false) List<String> options,
      @RequestParam(name = "required", required = false) List<String> required,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    request.execute(
        new RequestFollowUpCommand(
            recruiter, application, drafts(prompts, types, options, required)));
    fill(model, recruiter, application);
    model.addAttribute(
        "notice", "Solicitud enviada. El candidato recibió un aviso; su proceso sigue igual.");
    return SECTION;
  }

  // Filas en paralelo: las que llegan sin pregunta se ignoran (el formulario siempre trae tres).
  private static List<FollowUpRequest.ItemDraft> drafts(
      List<String> prompts, List<String> types, List<String> options, List<String> required) {
    List<FollowUpRequest.ItemDraft> drafts = new ArrayList<>();
    for (int i = 0; prompts != null && i < prompts.size(); i++) {
      if (prompts.get(i) == null || prompts.get(i).isBlank()) {
        continue;
      }
      QuestionType type = typeOf(at(types, i));
      List<String> choices =
          type != null && type.hasOptions() && at(options, i) != null
              ? Arrays.stream(at(options, i).split(",")).map(String::strip).toList()
              : List.of();
      drafts.add(
          new FollowUpRequest.ItemDraft(
              prompts.get(i), type, "true".equals(at(required, i)), choices));
    }
    return drafts;
  }

  private static String at(List<String> values, int i) {
    return values != null && i < values.size() ? values.get(i) : null;
  }

  private static QuestionType typeOf(String raw) {
    try {
      return raw == null ? null : QuestionType.valueOf(raw);
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  private void fill(Model model, AccountId recruiter, UUID application) {
    List<FollowUpView> views = list.execute(new ListFollowUpsQuery(recruiter, application));
    model.addAttribute("applicationId", application);
    model.addAttribute("followUps", views.stream().map(FollowUpScreenController::shown).toList());
    model.addAttribute(
        "pendingFull",
        views.stream().filter(v -> "PENDING".equals(v.status())).count()
            >= RequestFollowUpService.MAX_PENDING);
    model.addAttribute("rows", java.util.stream.IntStream.range(0, FORM_ROWS).boxed().toList());
    model.addAttribute("types", TYPES);
  }

  static Shown shown(FollowUpView view) {
    return new Shown(
        "PENDING".equals(view.status()) ? "Pendiente" : "Respondida",
        PipelineLabels.day(view.createdAt()),
        PipelineLabels.day(view.respondedAt()),
        view.items().stream()
            .map(
                i ->
                    new Line(
                        i.prompt(),
                        answer(i),
                        i.file() == null || i.file().erased() ? null : i.file().id()))
            .toList());
  }

  static String answer(FollowUpView.Item item) {
    if (item.file() != null) {
      return AnswerLabels.fileName(item.file());
    }
    if (item.answer().isEmpty()) {
      return "—";
    }
    if (!QuestionType.YES_NO.name().equals(item.type())) {
      return String.join(", ", item.answer());
    }
    return Boolean.parseBoolean(item.answer().get(0)) ? "Sí" : "No";
  }

  // ---- errores: HTML en la zona de errores de la página ----

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(ValidationFailedException failure, Model model) {
    boolean tooMany = failure.violations().stream().anyMatch(v -> "pending".equals(v.field()));
    return error(
        model,
        tooMany
            ? "Ya hay tres solicitudes sin responder: espera a que el candidato conteste."
            : "Revisa las preguntas: cada una necesita su texto, y las de opción al menos dos"
                + " opciones distintas separadas por comas.");
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String finished(Model model) {
    return error(model, "Esta postulación ya terminó: no se le puede pedir más información.");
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

  private static String error(Model model, String message) {
    model.addAttribute("errors", List.of(message));
    return ERRORS;
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
