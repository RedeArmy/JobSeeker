package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.RemoveSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.SaveQuestionCommand;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionLinkSuggestions;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkCommand;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkUseCase;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
  private final Banks banks;
  private final SuggestQuestionLinkUseCase suggest;
  private final ManagePage page;

  public ApplicationQuestionScreenController(
      GetApplicationQuestionsUseCase get,
      ManageApplicationQuestionsUseCase manage,
      ListStandardQuestionsUseCase standard,
      ListSavedQuestionsUseCase saved,
      ManageSavedQuestionsUseCase manageSaved,
      SuggestQuestionLinkUseCase suggest,
      ManagePage page) {
    this.get = get;
    this.manage = manage;
    this.banks = new Banks(standard, saved, manageSaved);
    this.suggest = suggest;
    this.page = page;
  }

  /** Las bolsas de las que se copia y en las que se guarda (BR-APPQ-10 y 12). */
  private record Banks(
      ListStandardQuestionsUseCase standard,
      ListSavedQuestionsUseCase saved,
      ManageSavedQuestionsUseCase manageSaved) {}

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
   * Una copia de una bolsa (BR-APPQ-11). De la estándar, el reclutador elige si es obligatoria y lo
   * que pida su campo (la habilidad, el idioma o el país); una guardada se copia como se guardó. La
   * copia es de la vacante.
   *
   * @param choice `standard:<id>` o `saved:<id>`
   */
  record CopyForm(String choice, Boolean required, String fieldParameter, Long version) {}

  @PostMapping(ONE + "/standard")
  String copy(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute CopyForm form,
      Model model) {
    ApplicationQuestionDraft added = chosen(caller(principal), form);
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

  // Solo se ofrece lo que hoy está en la bolsa; lo demás se rechaza sin tocar la vacante.
  private ApplicationQuestionDraft chosen(AccountId recruiter, CopyForm form) {
    String choice = form.choice() == null ? "" : form.choice();
    if (choice.startsWith(ManagePage.BankOption.SAVED)) {
      String id = choice.substring(ManagePage.BankOption.SAVED.length());
      return banks.saved().execute(recruiter).questions().stream()
          .filter(q -> q.id().toString().equals(id))
          .findFirst()
          .map(SavedQuestion::copy)
          .orElseThrow(ApplicationQuestionScreenController::notInBank);
    }
    String id = choice.replaceFirst("^" + ManagePage.BankOption.STANDARD, "");
    StandardQuestion standard =
        banks.standard().execute(recruiter).stream()
            .filter(q -> q.id().toString().equals(id))
            .findFirst()
            .orElseThrow(ApplicationQuestionScreenController::notInBank);
    String parameter =
        form.fieldParameter() == null || form.fieldParameter().isBlank()
            ? null
            : form.fieldParameter().strip();
    return standard.content().copy(standard.id(), form.required(), parameter);
  }

  private static ValidationFailedException notInBank() {
    return new ValidationFailedException(List.of(new FieldViolation("standardId", "UNKNOWN")));
  }

  /** BR-APPQ-12: guardar una pregunta de la vacante en la bolsa que hoy se ve; no la cambia. */
  @PostMapping(ONE + "/{position}/saved")
  String save(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable(POSITION) int position,
      Model model) {
    ApplicationQuestionsView current =
        get.execute(new GetApplicationQuestionsQuery(caller(principal), postingId(id)));
    checkPosition(current.questions(), position);
    banks
        .manageSaved()
        .save(
            new SaveQuestionCommand(
                caller(principal),
                ApplicationQuestionsContract.Question.from(current.questions().get(position))
                    .draft()));
    return page.content(
        principal, model, page.owned(principal, id), "Pregunta guardada en la bolsa.");
  }

  /** Quitar una guardada de la bolsa; las vacantes que la copiaron la conservan. */
  @DeleteMapping("/app/jobs/{id}/saved-questions/{saved}")
  String unsave(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable("saved") String saved,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    UUID savedId;
    try {
      savedId = UUID.fromString(saved);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
    banks
        .manageSaved()
        .remove(new RemoveSavedQuestionCommand(caller(principal), savedId, version(expected)));
    return page.content(
        principal, model, page.owned(principal, id), "Pregunta quitada de la bolsa.");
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

  /**
   * BR-APPQ-04: los campos del perfil parecidos a una pregunta sin vínculo. No cambia la vacante:
   * vuelve a pintar la pantalla con las sugerencias debajo de esa pregunta.
   */
  @PostMapping(ONE + "/{position}/link-suggestions")
  String suggestLink(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable(POSITION) int position,
      Model model) {
    ApplicationQuestionsView current =
        get.execute(new GetApplicationQuestionsQuery(caller(principal), postingId(id)));
    checkPosition(current.questions(), position);
    ApplicationQuestion question = current.questions().get(position);
    if (question.linked()) {
      throw new StaleStateException();
    }
    QuestionLinkSuggestions found =
        suggest.execute(new SuggestQuestionLinkCommand(caller(principal), question.prompt()));
    model.addAttribute("linkSuggestions", LinkSuggestions.of(position, found));
    return page.content(principal, model, page.owned(principal, id), null);
  }

  /** Lo sugerido para la pregunta de una posición, listo para pintar. */
  record LinkSuggestions(int position, boolean available, List<LinkChoice> choices) {

    static LinkSuggestions of(int position, QuestionLinkSuggestions found) {
      return new LinkSuggestions(
          position,
          found.available(),
          found.suggestions().stream()
              .map(
                  s ->
                      new LinkChoice(
                          s.field().name(),
                          JobLabels.fieldName(s.field()),
                          s.field().parameter() != ProfileField.Parameter.NONE))
              .toList());
    }
  }

  /** Un campo sugerido; si necesita parámetro (habilidad, idioma o país), se pide al aceptar. */
  record LinkChoice(String field, String label, boolean needsParameter) {}

  /**
   * El reclutador acepta una sugerencia: la pregunta queda vinculada con origen
   * `AI_SUGGESTED_ACCEPTED` y toma el formato del campo (BR-APPQ-04 y 14).
   */
  @PutMapping(ONE + "/{position}/link")
  String acceptLink(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable(POSITION) int position,
      @RequestParam("field") ProfileField field,
      @RequestParam(name = "fieldParameter", required = false) String parameter,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replace(
        principal,
        id,
        version(expected),
        current -> {
          checkPosition(current, position);
          ApplicationQuestionDraft was = current.get(position);
          if (was.field() != null) {
            throw new StaleStateException();
          }
          current.set(
              position,
              new ApplicationQuestionDraft(
                  null,
                  was.prompt(),
                  was.required(),
                  null,
                  field,
                  parameter == null || parameter.isBlank() ? null : parameter.strip(),
                  MappingSource.AI_SUGGESTED_ACCEPTED,
                  was.origin(),
                  was.originId()));
          return current;
        },
        model,
        "Pregunta vinculada al perfil.");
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
