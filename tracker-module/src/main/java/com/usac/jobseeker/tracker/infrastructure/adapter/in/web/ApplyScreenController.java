package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedApplication;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.IdempotencyKeyReusedException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Postular desde la pantalla de una vacante (TD-050). `tracker` no escribe postulaciones: llama a
 * `submitapplication` de `ats`, igual que la API, con la clave de idempotencia que la pantalla de
 * `job` puso en el formulario, así que un doble clic devuelve la misma postulación.
 *
 * <p>Todo rechazo es un `422` con un mensaje en español que reemplaza solo la zona de errores
 * (`#apply-errors` en la plantilla de `job`): en esa pantalla el formulario sigue ahí para volver a
 * intentarlo cuando se corrija lo que faltaba.
 */
@Controller
public class ApplyScreenController {

  private static final String DONE_FRAGMENT = "tracker/apply :: done";
  private static final String ERRORS_FRAGMENT = "tracker/apply :: errors";
  private static final String ERRORS = "errors";
  private static final String LINKS = "links";
  private static final String MY_APPLICATIONS = "/app/applications";

  // Qué falta y dónde se completa: los códigos son de `cv` (MissingRequirement), estables.
  private static final Map<String, Link> WHERE_TO_COMPLETE =
      Map.of(
          "FULL_NAME", new Link("Tu nombre completo, en tu perfil profesional", "/app/profile"),
          "CONTACT",
              new Link(
                  "Un correo de contacto, en tu perfil de candidato", "/app/candidate-profile"),
          "CV", new Link("Un CV subido", "/app/candidate-cv"));

  private final SubmitApplicationUseCase submit;

  public ApplyScreenController(SubmitApplicationUseCase submit) {
    this.submit = submit;
  }

  @PostMapping("/app/jobs/{id}/application")
  String apply(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "idempotencyKey", required = false) String key,
      Model model) {
    SubmittedApplication sent =
        submit.execute(
            new SubmitApplicationCommand(
                new AccountId(UUID.fromString(principal.getName())),
                uuidOrNotFound(id),
                key == null || key.isBlank() ? null : key));
    model.addAttribute("applicationId", sent.applicationId());
    return DONE_FRAGMENT;
  }

  // ---- rechazos: un 422 con su mensaje ----

  @ExceptionHandler(ApplicationRequirementsMissingException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String missing(ApplicationRequirementsMissingException missing, Model model) {
    model.addAttribute(ERRORS, List.of("Antes de postular te falta:"));
    model.addAttribute(
        LINKS,
        missing.missing().stream()
            .map(code -> WHERE_TO_COMPLETE.getOrDefault(code, new Link(code, "/app/home")))
            .toList());
    return ERRORS_FRAGMENT;
  }

  // BR-ELIG-03: qué regla incumple y, si le falta el dato, dónde completarlo.
  @ExceptionHandler(ApplicationNotEligibleException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notEligible(ApplicationNotEligibleException denied, Model model) {
    model.addAttribute(ERRORS, List.of("No cumples los requisitos para postular a esta vacante:"));
    model.addAttribute(
        LINKS,
        denied.unmet().stream()
            .map(
                rule ->
                    new Link(EligibilityMessages.describe(rule), EligibilityMessages.where(rule)))
            .toList());
    return ERRORS_FRAGMENT;
  }

  @ExceptionHandler(ApplicationDeniedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String denied(ApplicationDeniedException denied, Model model) {
    if (denied.reason() == ApplicationDeniedException.Reason.ALREADY_APPLIED) {
      model.addAttribute(LINKS, List.of(new Link("Ver mis postulaciones", MY_APPLICATIONS)));
      return error(model, "Ya postulaste a esta vacante.");
    }
    return error(model, "No puedes postular a una vacante tuya.");
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notAccepting(Model model) {
    return error(model, "Esta vacante dejó de recibir postulaciones.");
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String gone(Model model) {
    return error(model, "Esta vacante ya no está disponible.");
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notCandidate(Model model) {
    return error(model, "Para postular, tu cuenta necesita la capacidad de candidato.");
  }

  // Una clave rota o reutilizada solo sale de una página vieja o manipulada: recargar da otra.
  @ExceptionHandler({ValidationFailedException.class, IdempotencyKeyReusedException.class})
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String reload(Model model) {
    return error(model, "No se pudo enviar. Recarga la página e inténtalo de nuevo.");
  }

  private static String error(Model model, String message) {
    model.addAttribute(ERRORS, List.of(message));
    return ERRORS_FRAGMENT;
  }

  private static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  /** Un enlace para completar lo que falta. */
  record Link(String text, String href) {}
}
