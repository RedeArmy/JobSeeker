package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsUseCase;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationUseCase;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedApplication;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.ApplicationDeniedException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationRequirementsMissingException;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.IdempotencyKeyReusedException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormQuery;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormUseCase;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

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
  private static final String FORM_FRAGMENT = "tracker/apply :: form";
  private static final String ANSWERS = "answers";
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
  private final PrefillApplicationFormUseCase prefill;
  private final Invitations invitations;
  private final UploadAnswerFileUseCase upload;

  /** Aceptar una invitación también es postular (BR-VIS-10 y 12), con el mismo formulario. */
  record Invitations(ListMyInvitationsUseCase list, RespondInvitationUseCase respond) {}

  public ApplyScreenController(
      SubmitApplicationUseCase submit,
      PrefillApplicationFormUseCase prefill,
      ListMyInvitationsUseCase invitations,
      RespondInvitationUseCase respond,
      UploadAnswerFileUseCase upload) {
    this.upload = upload;
    this.submit = submit;
    this.prefill = prefill;
    this.invitations = new Invitations(invitations, respond);
  }

  /**
   * El formulario de la vacante (TDD de ats y tracker §10.6), que la pantalla de la vacante carga
   * en su zona de postular. Sin preguntas es el botón de un clic de siempre.
   */
  @GetMapping("/app/jobs/{id}/application-form")
  String form(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "idempotencyKey", required = false) String key,
      Model model) {
    UUID job = uuidOrNotFound(id);
    fillForm(model, caller(principal), job, "/app/jobs/" + job + "/application");
    model.addAttribute("idempotencyKey", key);
    return FORM_FRAGMENT;
  }

  @PostMapping("/app/jobs/{id}/application")
  String apply(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "idempotencyKey", required = false) String key,
      @RequestParam MultiValueMap<String, String> params,
      @RequestParam(required = false) MultiValueMap<String, MultipartFile> files,
      Model model) {
    // BR-APPQ-01: los archivos se suben antes y su id es el valor de la respuesta.
    AccountId candidate = caller(principal);
    ApplicationFormLines.attachUploads(upload, candidate, params, files);
    SubmittedApplication sent =
        submit.execute(
            new SubmitApplicationCommand(
                candidate,
                uuidOrNotFound(id),
                key == null || key.isBlank() ? null : key,
                ApplicationFormLines.submitted(params)));
    model.addAttribute("applicationId", sent.applicationId());
    return DONE_FRAGMENT;
  }

  /**
   * Aceptar una invitación a una vacante con preguntas: la lista de invitaciones lleva aquí cuando
   * el envío de un clic no basta (BR-APPQ-02).
   */
  @GetMapping("/app/invitations/{id}/acceptance-form")
  String invitationForm(Principal principal, @PathVariable("id") String id, Model model) {
    AccountId candidate = caller(principal);
    UUID invitation = uuidOrNotFound(id);
    // Una página entera, no un fragmento: si ya no existe se vuelve a la lista con su aviso.
    try {
      UUID job =
          invitations.list().execute(candidate).stream()
              .filter(i -> i.invitationId().equals(invitation))
              .findFirst()
              .orElseThrow(NotFoundException::new)
              .jobPostingId();
      fillForm(model, candidate, job, "/app/invitations/" + invitation + "/answers");
    } catch (NotFoundException _) {
      return "redirect:/app/invitations?message=gone";
    }
    return "tracker/invitation-form";
  }

  @PostMapping("/app/invitations/{id}/answers")
  String acceptWithAnswers(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam MultiValueMap<String, String> params,
      @RequestParam(required = false) MultiValueMap<String, MultipartFile> files,
      Model model) {
    AccountId candidate = caller(principal);
    ApplicationFormLines.attachUploads(upload, candidate, params, files);
    UUID application =
        invitations
            .respond()
            .execute(
                new RespondInvitationCommand(
                    candidate, uuidOrNotFound(id), true, ApplicationFormLines.submitted(params)))
            .orElseThrow();
    model.addAttribute("applicationId", application);
    return DONE_FRAGMENT;
  }

  private void fillForm(Model model, AccountId candidate, UUID job, String action) {
    ApplicationForm form = prefill.execute(new PrefillApplicationFormQuery(candidate, job));
    model.addAttribute("action", action);
    model.addAttribute(ApplicationFormLines.FINGERPRINT, form.fingerprint());
    model.addAttribute("questions", ApplicationFormLines.of(form));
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

  @ExceptionHandler(FileRejectedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String fileRejected(FileRejectedException rejected, Model model) {
    return error(model, AnswerUploads.message(rejected));
  }

  // ADR-0021 §7: sin almacén o sin antivirus no se acepta nada; se puede reintentar.
  @ExceptionHandler(UpstreamUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  String storageDown(Model model) {
    return error(model, "No pudimos guardar el archivo ahora. Inténtalo de nuevo en unos minutos.");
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

  // BR-APPQ-13: las preguntas cambiaron desde que se cargó la página; no se guardó nada.
  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String formChanged(Model model) {
    return error(
        model, "Las preguntas de esta vacante cambiaron. Recarga la página para responderlas.");
  }

  // BR-APPQ-02 y 06: qué le falta a cada pregunta, por su número en el formulario.
  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(ValidationFailedException invalid, Model model) {
    List<String> messages =
        invalid.violations().stream()
            .map(ApplyScreenController::answerMessage)
            .filter(m -> m != null)
            .toList();
    if (messages.isEmpty()) {
      return reload(model);
    }
    model.addAttribute(ERRORS, messages);
    return ERRORS_FRAGMENT;
  }

  private static String answerMessage(FieldViolation violation) {
    if (!violation.field().startsWith(ANSWERS)) {
      return null;
    }
    String field = violation.field();
    String which =
        field.length() > ANSWERS.length() + 1
            ? "Pregunta "
                + (Integer.parseInt(field.substring(ANSWERS.length() + 1, field.length() - 1)) + 1)
                + ": "
            : "";
    return which
        + switch (violation.code()) {
          case "REQUIRED" -> "falta la respuesta.";
          case "NOT_CONFIRMED" -> "confirma la respuesta tomada de tu perfil, o cámbiala.";
          default -> "la respuesta no es válida.";
        };
  }

  // Una clave rota o reutilizada solo sale de una página vieja o manipulada: recargar da otra.
  @ExceptionHandler(IdempotencyKeyReusedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String reload(Model model) {
    return error(model, "No se pudo enviar. Recarga la página e inténtalo de nuevo.");
  }

  private static String error(Model model, String message) {
    model.addAttribute(ERRORS, List.of(message));
    return ERRORS_FRAGMENT;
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

  /** Un enlace para completar lo que falta. */
  record Link(String text, String href) {}
}
