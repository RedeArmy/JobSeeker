package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.CreateStandardQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionBank;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionStatusCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.UpdateStandardQuestionCommand;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import java.security.Principal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La pantalla del operador sobre la bolsa de preguntas estándar (BR-APPQ-10): añadir, corregir,
 * retirar y devolver. Formularios clásicos con redirección tras cada cambio, como la verificación
 * de reclutadores; un rechazo repinta la pantalla con el motivo.
 */
@Controller
public class OperatorStandardQuestionScreenController {

  private static final String PATH = "/app/operator/standard-questions";
  private static final String ONE = PATH + "/{id}";
  private static final String VIEW = "job/operator-standard-questions";
  private static final String BACK = "redirect:" + PATH + "?notice=";

  // Lo que viaja en la URL es el código, nunca un texto.
  private static final Map<String, String> NOTICES =
      Map.of(
          "created", "Pregunta añadida a la bolsa.",
          "updated", "Pregunta corregida. Las vacantes que ya la copiaron no cambian.",
          "retired", "Pregunta retirada: ya no se ofrece, pero las copias la conservan.",
          "restored", "Pregunta de nuevo en la bolsa.");

  private final ManageStandardQuestionsUseCase manage;

  public OperatorStandardQuestionScreenController(ManageStandardQuestionsUseCase manage) {
    this.manage = manage;
  }

  /** Lo que escribe el operador; las opciones van una por línea, como en la vacante. */
  record QuestionForm(
      QuestionCategory category,
      QuestionType type,
      String prompt,
      String options,
      ProfileField field,
      Long version) {

    StandardQuestionDraft draft() {
      List<String> lines =
          options == null || options.isBlank()
              ? null
              : Arrays.stream(options.replace("\r\n", "\n").split("\n"))
                  .map(String::strip)
                  .filter(line -> !line.isEmpty())
                  .toList();
      // BR-APPQ-14: con un dato del perfil el tipo lo fija el dato; el selector de tipo, que el
      // formulario siempre envía, se ignora.
      return new StandardQuestionDraft(
          category,
          field == null ? type : null,
          prompt == null ? null : prompt.replace("\r\n", "\n"),
          lines,
          field);
    }
  }

  /** Una pregunta como se lista, con sus etiquetas en palabras. */
  record Row(
      String id,
      String category,
      String categoryLabel,
      String type,
      String typeLabel,
      String prompt,
      String options,
      String optionsShown,
      String field,
      String fieldLabel,
      boolean active,
      boolean seed,
      long version) {

    static Row of(StandardQuestion q) {
      var c = q.content();
      return new Row(
          q.id().toString(),
          c.category().name(),
          JobLabels.questionCategory(c.category()),
          c.type().name(),
          JobLabels.questionType(c.type()),
          c.prompt(),
          String.join("\n", c.options()),
          String.join(" · ", c.options()),
          c.field() == null ? "" : c.field().name(),
          c.field() == null ? null : JobLabels.fieldName(c.field()),
          q.active(),
          q.source() == StandardQuestion.Source.SEED,
          q.version());
    }
  }

  @GetMapping(PATH)
  String page(
      Principal principal,
      @RequestParam(name = "notice", required = false) String notice,
      Model model) {
    fill(principal, model);
    model.addAttribute("notice", notice == null ? null : NOTICES.get(notice));
    return VIEW;
  }

  @PostMapping(PATH)
  String create(Principal principal, @ModelAttribute QuestionForm form) {
    manage.create(new CreateStandardQuestionCommand(caller(principal), form.draft()));
    return BACK + "created";
  }

  @PostMapping(ONE)
  String update(
      Principal principal, @PathVariable("id") String id, @ModelAttribute QuestionForm form) {
    manage.update(
        new UpdateStandardQuestionCommand(
            caller(principal), questionId(id), version(form.version()), form.draft()));
    return BACK + "updated";
  }

  @PostMapping(ONE + "/retirement")
  String retire(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "version", required = false) Long expected) {
    manage.retire(
        new StandardQuestionStatusCommand(caller(principal), questionId(id), version(expected)));
    return BACK + "retired";
  }

  @PostMapping(ONE + "/restoration")
  String restore(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "version", required = false) Long expected) {
    manage.restore(
        new StandardQuestionStatusCommand(caller(principal), questionId(id), version(expected)));
    return BACK + "restored";
  }

  // ---- rechazos: se repinta la pantalla con el motivo ----

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(Principal principal, ValidationFailedException failure, Model model) {
    return rejected(principal, model, JobMessages.standardQuestion(failure.violations()));
  }

  @ExceptionHandler(BindException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String unreadable(Principal principal, Model model) {
    return rejected(principal, model, List.of("Revisa los valores del formulario."));
  }

  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  String stale(Principal principal, Model model) {
    return rejected(
        principal,
        model,
        List.of(
            "Otra persona cambió esa pregunta mientras la veías. Revísala y repite tu cambio."));
  }

  // Para quien no es operador la pantalla no existe (BR-ACCT-11); una pregunta que no existe
  // responde igual.
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "job/not-found";
  }

  // ---- auxiliares ----

  private void fill(Principal principal, Model model) {
    StandardQuestionBank bank = manage.list(caller(principal));
    model.addAttribute("rows", bank.questions().stream().map(Row::of).toList());
    model.addAttribute("configurable", bank.configurable());
    model.addAttribute("categories", labelled(QuestionCategory.values()));
    model.addAttribute("types", types());
    model.addAttribute("fields", fields());
  }

  private String rejected(Principal principal, Model model, List<String> errors) {
    fill(principal, model);
    model.addAttribute("errors", errors);
    return VIEW;
  }

  private static Map<String, String> labelled(QuestionCategory[] values) {
    Map<String, String> options = new LinkedHashMap<>();
    for (QuestionCategory value : values) {
      options.put(value.name(), JobLabels.questionCategory(value));
    }
    return options;
  }

  private static Map<String, String> types() {
    Map<String, String> options = new LinkedHashMap<>();
    for (QuestionType value : QuestionType.values()) {
      options.put(value.name(), JobLabels.questionType(value));
    }
    return options;
  }

  private static Map<String, String> fields() {
    Map<String, String> options = new LinkedHashMap<>();
    for (ProfileField value : ProfileField.values()) {
      options.put(value.name(), JobLabels.fieldName(value));
    }
    return options;
  }

  // Un identificador que no es un UUID no puede existir: se trata como inexistente.
  private static UUID questionId(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
