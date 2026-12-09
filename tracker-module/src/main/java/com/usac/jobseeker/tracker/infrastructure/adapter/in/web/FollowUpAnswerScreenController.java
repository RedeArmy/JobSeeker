package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpUseCase;
import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsUseCase;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.HashMap;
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
 * Las solicitudes de información que recibió el candidato sobre una postulación, y su respuesta
 * (BR-FUP-04). `tracker` solo muestra y llama a `ats`, que guarda. Responder es voluntario y no
 * cambia la postulación (BR-FUP-05); se dice en la pantalla para que nadie se sienta obligado.
 */
@Controller
public class FollowUpAnswerScreenController {

  private static final String BASE = "/app/applications/{id}/follow-ups";
  private static final String SECTION = "tracker/follow-ups :: section";
  private static final String ANSWER_PREFIX = "answer-";

  private final ListFollowUpsUseCase list;
  private final AnswerFollowUpUseCase answering;
  private final UploadAnswerFileUseCase upload;

  public FollowUpAnswerScreenController(
      ListFollowUpsUseCase list, AnswerFollowUpUseCase answer, UploadAnswerFileUseCase upload) {
    this.upload = upload;
    this.list = list;
    this.answering = answer;
  }

  /** Una solicitud lista para mostrarse o responderse. */
  public record Shown(UUID id, boolean pending, String askedOn, List<FollowUpView.Item> items) {}

  @GetMapping(BASE)
  String followUps(Principal principal, @PathVariable("id") String id, Model model) {
    fill(model, caller(principal), uuidOrNotFound(id));
    return SECTION;
  }

  @PostMapping(BASE + "/{followUpId}/answers")
  String answer(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("followUpId") String followUpId,
      @RequestParam MultiValueMap<String, String> form,
      @RequestParam(required = false) MultiValueMap<String, MultipartFile> files,
      Model model) {
    AccountId candidate = caller(principal);
    UUID application = uuidOrNotFound(id);
    // BR-APPQ-01: el archivo se sube aparte y su id es el valor de la respuesta.
    AnswerUploads.apply(upload, candidate, form, files, "file-", ANSWER_PREFIX);
    answering.execute(
        new AnswerFollowUpCommand(candidate, uuidOrNotFound(followUpId), answersOf(form)));
    fill(model, candidate, application);
    model.addAttribute("notice", "Respuesta enviada. Gracias.");
    return SECTION;
  }

  // Cada pregunta llega como `answer-<posición>`, con varios valores si es de opción múltiple.
  private static Map<Integer, List<String>> answersOf(MultiValueMap<String, String> form) {
    Map<Integer, List<String>> answers = new HashMap<>();
    form.forEach(
        (name, values) -> {
          if (name.startsWith(ANSWER_PREFIX)) {
            try {
              answers.put(Integer.parseInt(name.substring(ANSWER_PREFIX.length())), values);
            } catch (NumberFormatException _) {
              throw new NotFoundException();
            }
          }
        });
    return answers;
  }

  private void fill(Model model, AccountId candidate, UUID application) {
    model.addAttribute("applicationId", application);
    model.addAttribute(
        "followUps",
        list.execute(new ListFollowUpsQuery(candidate, application)).stream()
            .map(
                v ->
                    new Shown(
                        v.id(),
                        "PENDING".equals(v.status()),
                        ApplicationLabels.day(v.createdAt()),
                        v.items()))
            .toList());
  }

  // ---- errores: HTML en la zona de errores de la página ----

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(Model model) {
    return error(
        model, "Revisa tus respuestas: responde las obligatorias y usa un número donde se pide.");
  }

  @ExceptionHandler(FileRejectedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String fileRejected(FileRejectedException rejected, Model model) {
    return error(model, AnswerUploads.message(rejected));
  }

  @ExceptionHandler(UpstreamUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  String storageDown(Model model) {
    return error(model, "No pudimos guardar el archivo ahora. Inténtalo de nuevo en unos minutos.");
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String already(Model model) {
    return error(model, "Ya respondiste esta solicitud. Recarga la página para verla.");
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "tracker/not-found";
  }

  private static String error(Model model, String message) {
    model.addAttribute("errors", List.of(message));
    return "tracker/follow-ups :: errors";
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
