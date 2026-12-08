package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsUseCase;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Las preguntas de postulación en la pantalla de gestión (TDD de job §10.9, sub-paso 1). Son los
 * mismos casos de uso que la API: cada acción arma el conjunto entero sobre el guardado, con la
 * versión que se estaba viendo, y vuelve a pintar la pantalla completa.
 */
@Controller
public class ApplicationQuestionScreenController {

  private static final String ONE = "/app/jobs/{id}/questions";
  private static final String ID = "id";
  private static final String POSITION = "position";
  private static final String VERSION = "version";
  private static final String ERRORS = "job/manage :: errors";

  private final GetApplicationQuestionsUseCase get;
  private final ManageApplicationQuestionsUseCase manage;
  private final ListStandardQuestionsUseCase bank;
  private final ManagePage page;

  public ApplicationQuestionScreenController(
      GetApplicationQuestionsUseCase get,
      ManageApplicationQuestionsUseCase manage,
      ListStandardQuestionsUseCase bank,
      ManagePage page) {
    this.get = get;
    this.manage = manage;
    this.bank = bank;
    this.page = page;
  }

  /**
   * Una pregunta nueva. Libre: tipo, texto y, si es de opción, una opción por línea. Vinculada: el
   * campo del perfil y lo que necesite (habilidad, idioma o país); el tipo lo pone el campo.
   */
  record QuestionForm(
      QuestionType type,
      String prompt,
      Boolean required,
      String options,
      ProfileField field,
      String fieldParameter,
      Long version) {

    ApplicationQuestionDraft draft() {
      // El navegador envía los saltos de línea como CRLF; cada línea no vacía es una opción.
      List<String> lines =
          options == null || options.isBlank()
              ? null
              : Arrays.stream(options.replace("\r\n", "\n").split("\n"))
                  .map(String::strip)
                  .filter(line -> !line.isEmpty())
                  .toList();
      String text = prompt == null ? null : prompt.replace("\r\n", "\n");
      String parameter =
          fieldParameter == null || fieldParameter.isBlank() ? null : fieldParameter.strip();
      return new ApplicationQuestionDraft(type, text, required, lines, field, parameter, null);
    }
  }

  @PostMapping(ONE)
  String add(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute QuestionForm form,
      Model model) {
    ApplicationQuestionDraft added = form.draft();
    return replace(
        principal,
        id,
        version(form.version()),
        current -> {
          current.add(added);
          return current;
        },
        model,
        "Pregunta añadida.");
  }

  /**
   * Una copia de la bolsa estándar (BR-APPQ-11): el reclutador elige la pregunta, si es obligatoria
   * y lo que pida su campo (la habilidad, el idioma o el país). La copia es de la vacante.
   */
  record CopyForm(String standardId, Boolean required, String fieldParameter, Long version) {}

  @PostMapping(ONE + "/standard")
  String copy(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute CopyForm form,
      Model model) {
    StandardQuestion chosen =
        bank.execute(caller(principal)).stream()
            .filter(q -> q.id().toString().equals(form.standardId()))
            .findFirst()
            .orElseThrow(
                () ->
                    new ValidationFailedException(
                        List.of(new FieldViolation("standardId", "UNKNOWN"))));
    String parameter =
        form.fieldParameter() == null || form.fieldParameter().isBlank()
            ? null
            : form.fieldParameter().strip();
    ApplicationQuestionDraft added = chosen.content().copy(chosen.id(), form.required(), parameter);
    return replace(
        principal,
        id,
        version(form.version()),
        current -> {
          current.add(added);
          return current;
        },
        model,
        "Pregunta añadida de la bolsa.");
  }

  @DeleteMapping(ONE + "/{position}")
  String remove(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable(POSITION) int position,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replace(
        principal,
        id,
        version(expected),
        current -> {
          checkPosition(current, position);
          current.remove(position);
          return current;
        },
        model,
        "Pregunta quitada.");
  }

  // El orden de la lista es el del formulario del candidato: subir cambia una con la anterior.
  @PutMapping(ONE + "/{position}/up")
  String moveUp(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable(POSITION) int position,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replace(
        principal,
        id,
        version(expected),
        current -> {
          checkPosition(current, position);
          if (position > 0) {
            current.add(position - 1, current.remove(position));
          }
          return current;
        },
        model,
        "Orden actualizado.");
  }

  // ---- rechazos: solo se reemplaza la zona de avisos, para no perder lo escrito ----

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(ValidationFailedException failure, Model model) {
    return rejected(model, JobMessages.describe(failure.violations()));
  }

  @ExceptionHandler(BindException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String unreadable(Model model) {
    return rejected(model, List.of("Revisa los valores del formulario."));
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notAllowedNow(Model model) {
    return rejected(model, List.of("Una vacante archivada ya no cambia sus preguntas."));
  }

  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  String stale(Model model) {
    return rejected(
        model,
        List.of("La vacante cambió desde que la abriste. Recarga la página y repite tu cambio."));
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "job/not-found";
  }

  // ---- auxiliares ----

  private String replace(
      Principal principal,
      String id,
      long expected,
      UnaryOperator<List<ApplicationQuestionDraft>> change,
      Model model,
      String notice) {
    ApplicationQuestionsView current =
        get.execute(new GetApplicationQuestionsQuery(caller(principal), postingId(id)));
    if (current.posting().version() != expected) {
      throw new StaleStateException();
    }
    List<ApplicationQuestionDraft> wanted = new ArrayList<>();
    current
        .questions()
        .forEach(q -> wanted.add(ApplicationQuestionsContract.Question.from(q).draft()));
    manage.execute(
        new ManageApplicationQuestionsCommand(
            caller(principal), postingId(id), expected, change.apply(wanted)));
    return page.content(principal, model, page.owned(principal, id), notice);
  }

  private static void checkPosition(List<?> current, int position) {
    if (position < 0 || position >= current.size()) {
      throw new StaleStateException();
    }
  }

  private static String rejected(Model model, List<String> messages) {
    model.addAttribute("errors", messages);
    return ERRORS;
  }
}
