package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static com.usac.jobseeker.tracker.infrastructure.adapter.in.web.ScreenRequests.caller;
import static com.usac.jobseeker.tracker.infrastructure.adapter.in.web.ScreenRequests.uuidOrNotFound;

import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.ListMyApplicationAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers.MyApplicationAnswer;
import com.usac.jobseeker.ats.application.usecase.withdrawapplication.WithdrawApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.withdrawapplication.WithdrawApplicationUseCase;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationQuery;
import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationUseCase;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsQuery;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsUseCase;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplication;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplicationsPage;
import java.security.Principal;
import java.util.List;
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
 * Las pantallas del candidato (Thymeleaf + HTMX, ADR-0005; tdd/ats-tracker-modules.md §8 y sub-paso
 * 6): sus postulaciones y el detalle de cada una. Retirar es de `ats` (`withdrawapplication`), y
 * esta pantalla solo lo llama: `tracker` no escribe nada. El token CSRF viaja en la cabecera que
 * pone la página (ADR-0020).
 */
@Controller
public class TrackerScreenController {

  private static final String BASE = "/app/applications";
  private static final String LIST_VIEW = "tracker/applications";
  private static final String DETAIL_VIEW = "tracker/application";
  private static final String CONTENT_FRAGMENT = "tracker/application :: content";
  private static final String ERRORS_FRAGMENT = "tracker/application :: errors";
  private static final String NOTICE = "notice";
  private static final String ERRORS = "errors";

  private final ListMyApplicationsUseCase list;
  private final GetMyApplicationUseCase get;
  private final WithdrawApplicationUseCase withdrawal;
  private final ListMyApplicationAnswersUseCase answers;

  public TrackerScreenController(
      ListMyApplicationsUseCase list,
      GetMyApplicationUseCase get,
      WithdrawApplicationUseCase withdrawal,
      ListMyApplicationAnswersUseCase answers) {
    this.list = list;
    this.get = get;
    this.withdrawal = withdrawal;
    this.answers = answers;
  }

  @GetMapping(BASE)
  String applications(
      Principal principal, @RequestParam(name = "page", defaultValue = "0") int page, Model model) {
    // En la pantalla un `page` torcido se corrige a la primera o a la última posible, en vez de
    // mostrar un error por algo que escribió quien edita la dirección.
    int shown = Math.max(0, Math.min(page, ListMyApplicationsQuery.MAX_PAGE));
    MyApplicationsPage found =
        list.execute(
            new ListMyApplicationsQuery(
                caller(principal), shown, ListMyApplicationsQuery.DEFAULT_SIZE));
    model.addAttribute("applications", found.items().stream().map(Row::of).toList());
    model.addAttribute("previous", shown > 0 ? shown - 1 : null);
    model.addAttribute("next", found.hasNext() ? shown + 1 : null);
    return LIST_VIEW;
  }

  @GetMapping(BASE + "/{id}")
  String application(Principal principal, @PathVariable("id") String id, Model model) {
    fill(model, caller(principal), uuidOrNotFound(id));
    return DETAIL_VIEW;
  }

  @PostMapping(BASE + "/{id}/withdrawal")
  String withdraw(Principal principal, @PathVariable("id") String id, Model model) {
    AccountId candidate = caller(principal);
    UUID application = uuidOrNotFound(id);
    withdrawal.execute(new WithdrawApplicationCommand(candidate, application));
    fill(model, candidate, application);
    model.addAttribute(
        NOTICE,
        "Retiraste tu postulación. Puedes volver a postular mientras la vacante la acepte.");
    return CONTENT_FRAGMENT;
  }

  // ---- errores: HTML en vez del sobre JSON de la API ----

  /** Ya terminó, o cambió desde que se leyó: se explica y se ofrece recargar. */
  @ExceptionHandler({InvalidTransitionException.class, StaleStateException.class})
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String cannotWithdraw(Model model) {
    model.addAttribute(
        ERRORS, List.of("Esta postulación ya no se puede retirar. Recarga la página para verla."));
    return ERRORS_FRAGMENT;
  }

  /** 404: no existe o es de otra persona, y no se distingue. */
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "tracker/not-found";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "tracker/forbidden";
  }

  // ---- auxiliares ----

  private void fill(Model model, AccountId candidate, UUID application) {
    MyApplication mine = get.execute(new GetMyApplicationQuery(candidate, application));
    model.addAttribute("mine", Row.of(mine));
    model.addAttribute(
        "history",
        mine.history().stream()
            .map(
                c ->
                    new Step(
                        ApplicationLabels.publicState(c.toStatus(), c.toStage()),
                        "CANDIDATE".equals(c.by()) ? "Tú" : "El reclutador",
                        ApplicationLabels.day(c.changedAt())))
            .toList());
    // BR-APPQ-09: lo que respondió al postular, con su origen, igual que lo ve el reclutador.
    model.addAttribute(
        "answers",
        answers.execute(candidate, application).stream()
            .map(
                a ->
                    new Answered(
                        a.prompt(),
                        answerText(a),
                        "AUTO_FILLED_FROM_PROFILE".equals(a.source())
                            ? "Tomada de tu perfil"
                            : "Escrita por ti",
                        a.file() == null || a.file().erased() ? null : a.file().id()))
            .toList());
  }

  private static String answerText(MyApplicationAnswer a) {
    if (a.file() != null) {
      return a.file().erased() ? "Archivo eliminado" : a.file().name();
    }
    if (a.value().isEmpty()) {
      return "Sin respuesta";
    }
    return String.join(
        ", ", a.value().stream().map(v -> ApplicationFormLines.label(a.field(), v)).toList());
  }

  /** Una respuesta del formulario de postulación ya lista para mostrar. */
  record Answered(String prompt, String answer, String origin, UUID fileId) {

    Answered(String prompt, String answer, String origin) {
      this(prompt, answer, origin, null);
    }
  }

  /** Una postulación ya lista para mostrar, sin lógica en la vista. */
  record Row(
      UUID id,
      String job,
      String jobMark,
      String state,
      boolean active,
      String appliedOn,
      String updatedOn) {

    static Row of(MyApplication a) {
      return new Row(
          a.applicationId(),
          a.jobTitle() == null ? "Vacante no disponible" : a.jobTitle(),
          ApplicationLabels.jobMark(a.jobStatus()),
          ApplicationLabels.publicState(a.status(), a.stage()),
          "ACTIVE".equals(a.status()),
          ApplicationLabels.day(a.appliedAt()),
          ApplicationLabels.day(a.updatedAt()));
    }
  }

  /** Un paso del historial: a dónde llegó, quién lo movió y cuándo (BR-TRACK-02). */
  record Step(String state, String by, String on) {}
}
