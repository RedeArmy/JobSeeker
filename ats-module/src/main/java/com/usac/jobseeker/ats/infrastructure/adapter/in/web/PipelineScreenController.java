package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageCommand;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageUseCase;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplication.ApplicationDetail;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationQuery;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvQuery;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsQuery;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelineItem;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelinePage;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesQuery;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesUseCase;
import com.usac.jobseeker.ats.application.usecase.listsubstages.SubstageBoard;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Las pantallas del pipeline del reclutador (Thymeleaf + HTMX, ADR-0005; sub-paso 6 del TDD de
 * `ats`), con los mismos casos de uso que la API. El tablero muestra las columnas públicas (D1) y,
 * aparte, las postulaciones terminadas; el detalle permite mover, decidir, reabrir y descargar el
 * CV. El token CSRF viaja en la cabecera que pone la página (ADR-0020).
 *
 * <p>Los conflictos (versión vieja, movimiento que no aplica, vacante archivada) responden `422`
 * con el mensaje: es el código con que HTMX reemplaza la zona de errores en estas pantallas.
 */
@Controller
public class PipelineScreenController {

  private static final String DETAIL_BASE = "/app/pipeline/applications/{id}";
  private static final String BOARD_VIEW = "ats/pipeline";
  private static final String DETAIL_VIEW = "ats/application";
  private static final String CONTENT_FRAGMENT = "ats/application :: content";
  private static final String ERRORS_FRAGMENT = "ats/application :: errors";
  private static final String NOTICE = "notice";
  private static final String ERRORS = "errors";
  private static final String ID = "id";
  private static final String VERSION = "version";
  private static final int BOARD_SIZE = ListJobApplicationsQuery.MAX_SIZE;

  private final ListJobApplicationsUseCase list;
  private final GetApplicationUseCase get;
  private final PipelineController.Moves moves;
  private final ListSubstagesUseCase substages;
  private final FeatureFlagsPort flags;

  public PipelineScreenController(
      ListJobApplicationsUseCase list,
      GetApplicationUseCase get,
      ChangeApplicationStageUseCase stage,
      DecideApplicationUseCase decide,
      ReopenApplicationUseCase reopen,
      GetApplicationCvUseCase cv,
      ListSubstagesUseCase substages,
      FeatureFlagsPort flags) {
    this.flags = flags;
    this.substages = substages;
    this.list = list;
    this.get = get;
    this.moves = new PipelineController.Moves(stage, decide, reopen, cv);
  }

  @GetMapping("/app/jobs/{id}/pipeline")
  String board(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "substageError", required = false) String substageError,
      Model model) {
    PipelinePage page =
        list.execute(
            new ListJobApplicationsQuery(
                caller(principal),
                uuidOrNotFound(id),
                null,
                null,
                null,
                ListJobApplicationsQuery.Sort.SCORE,
                0,
                BOARD_SIZE));
    // REQ-R-01: las etiquetas internas son del reclutador; el candidato nunca las ve (BR-TRACK-03).
    UUID job = uuidOrNotFound(id);
    SubstageBoard labels = substages.execute(new ListSubstagesQuery(caller(principal), job));
    Map<UUID, String> nameOf = new java.util.HashMap<>();
    labels.substages().forEach(s -> nameOf.put(s.id(), s.name()));
    List<Card> cards =
        page.content().stream()
            .map(
                item ->
                    Card.of(
                        item,
                        Optional.ofNullable(labels.assignments().get(item.applicationId()))
                            .map(nameOf::get)
                            .orElse(null)))
            .toList();
    model.addAttribute("jobId", job);
    // Solo dos códigos conocidos, con texto propio: nada de lo que llega en la URL se refleja.
    model.addAttribute("substageError", substageMessage(substageError));
    model.addAttribute(
        "substages",
        labels.substages().stream()
            .map(s -> new SubstageRow(s.id(), PipelineLabels.stage(s.stage().name()), s.name()))
            .toList());
    model.addAttribute(
        "stageChoices",
        PipelineLabels.COLUMNS.stream()
            .map(code -> Map.entry(code, PipelineLabels.stage(code)))
            .toList());
    model.addAttribute(
        "columns",
        PipelineLabels.COLUMNS.stream()
            .map(
                code ->
                    new Column(
                        PipelineLabels.stage(code),
                        cards.stream()
                            .filter(c -> c.active() && c.stageCode().equals(code))
                            .toList()))
            .toList());
    model.addAttribute("finished", cards.stream().filter(c -> !c.active()).toList());
    model.addAttribute("total", page.totalElements());
    // Un tablero muestra a lo sumo una página; por encima se avisa en vez de esconderlo.
    model.addAttribute("partial", page.truncated() || page.totalElements() > cards.size());
    return BOARD_VIEW;
  }

  @GetMapping(DETAIL_BASE)
  String application(Principal principal, @PathVariable(ID) String id, Model model) {
    fill(model, caller(principal), uuidOrNotFound(id));
    return DETAIL_VIEW;
  }

  @PostMapping(DETAIL_BASE + "/stage")
  String changeStage(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "stage", required = false) String stage,
      @RequestParam(name = VERSION, required = false) Long version,
      @RequestParam(name = "substageId", required = false) String substageId,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    moves
        .stage()
        .execute(
            new ChangeApplicationStageCommand(
                recruiter,
                application,
                parse(stage, PipelineStage.class),
                required(version),
                substageId == null || substageId.isBlank() ? null : uuidOrNotFound(substageId)));
    fill(model, recruiter, application);
    model.addAttribute(NOTICE, "Movida a «" + PipelineLabels.stage(stage) + "».");
    return CONTENT_FRAGMENT;
  }

  @PostMapping(DETAIL_BASE + "/decision")
  String decide(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "decision", required = false) String decision,
      @RequestParam(name = "reason", required = false) String reason,
      @RequestParam(name = VERSION, required = false) Long version,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    DecideApplicationCommand.Decision chosen =
        parse(decision, DecideApplicationCommand.Decision.class);
    moves
        .decide()
        .execute(
            new DecideApplicationCommand(
                recruiter,
                application,
                chosen,
                reason == null || reason.isBlank() ? null : parse(reason, RejectionReason.class),
                required(version)));
    fill(model, recruiter, application);
    model.addAttribute(
        NOTICE,
        chosen == DecideApplicationCommand.Decision.HIRED
            ? "Marcado como contratado."
            : "Descartado. El candidato verá «No continúa», sin el motivo.");
    return CONTENT_FRAGMENT;
  }

  @PostMapping(DETAIL_BASE + "/reopening")
  String reopen(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = VERSION, required = false) Long version,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    moves.reopen().execute(new ReopenApplicationCommand(recruiter, application, required(version)));
    fill(model, recruiter, application);
    model.addAttribute(NOTICE, "Reabierta en la columna que tenía.");
    return CONTENT_FRAGMENT;
  }

  // Una navegación, no una petición HTMX: redirige a la URL firmada (ADR-0021 §3).
  @GetMapping(DETAIL_BASE + "/cv")
  ResponseEntity<Void> cv(Principal principal, @PathVariable(ID) String id) {
    var url = moves.cv().execute(new GetApplicationCvQuery(caller(principal), uuidOrNotFound(id)));
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(url)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  // ---- errores: HTML en vez del sobre JSON de la API ----

  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String stale(Model model) {
    return error(model, "Alguien cambió esta postulación mientras la veías. Recarga para verla.");
  }

  @ExceptionHandler(InvalidTransitionException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalidTransition(Model model) {
    return error(model, "Ese cambio no aplica al estado actual de la postulación.");
  }

  @ExceptionHandler(InvalidStateException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalidState(Model model) {
    return error(model, "La vacante está archivada: este proceso ya no se puede reabrir.");
  }

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(ValidationFailedException failure, Model model) {
    boolean reason = failure.violations().stream().anyMatch(v -> "reason".equals(v.field()));
    return error(
        model,
        reason
            ? "Elige un motivo para descartar; el candidato no lo verá."
            : "Algún dato no es válido. Recarga la página e inténtalo de nuevo.");
  }

  /** 404: no existe, o su vacante es de otro reclutador o está eliminada; no se distingue. */
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "ats/not-found";
  }

  /** 410: el candidato eliminó su cuenta y su CV ya no existe (BR-DATA-05). */
  @ExceptionHandler(GoneException.class)
  @ResponseStatus(HttpStatus.GONE)
  String gone() {
    return "ats/cv-gone";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "ats/forbidden";
  }

  // ---- auxiliares ----

  // Solo dos códigos conocidos, con texto propio: nada de lo que llega en la URL se refleja.
  private static String substageMessage(String code) {
    if (code == null) {
      return null;
    }
    return switch (code) {
      case "duplicate" -> "Ya existe un estado con ese nombre en esa columna.";
      case "invalid" ->
          "El nombre debe tener de 1 a 60 caracteres y la columna no puede tener más de 8.";
      default -> null;
    };
  }

  private static String error(Model model, String message) {
    model.addAttribute(ERRORS, List.of(message));
    return ERRORS_FRAGMENT;
  }

  private void fill(Model model, AccountId recruiter, UUID application) {
    ApplicationDetail d = get.execute(new GetApplicationQuery(recruiter, application));
    ApplicantProfilesPort.Profile who = d.candidate();
    model.addAttribute("app", Detail.of(d));
    model.addAttribute(
        "discovery", flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter));
    model.addAttribute("candidate", who);
    model.addAttribute("score", PipelineLabels.score(d.score()));
    model.addAttribute("dimensions", dimensions(d.score().breakdown()));
    model.addAttribute(
        "history",
        d.history().stream()
            .map(
                c ->
                    new Step(
                        PipelineLabels.status(c.toStatus()),
                        PipelineLabels.stage(c.toStage()),
                        PipelineLabels.reason(c.rejectionReason()),
                        "RECRUITER".equals(c.by()) ? "Reclutador" : "Candidato",
                        PipelineLabels.day(c.changedAt())))
            .toList());
    model.addAttribute(
        "otherStages",
        PipelineLabels.COLUMNS.stream()
            .filter(code -> !code.equals(d.stage()))
            .map(code -> Map.entry(code, PipelineLabels.stage(code)))
            .toList());
    model.addAttribute("reasons", PipelineLabels.REASONS);
    model.addAttribute("answers", AnswerLabels.shown(d.answers()));
    // Los estados de esta columna entre los que elegir, y el que tiene hoy (solo el reclutador).
    SubstageBoard labels = substages.execute(new ListSubstagesQuery(recruiter, d.jobPostingId()));
    model.addAttribute(
        "stageSubstages",
        labels.substages().stream()
            .filter(s -> s.stage().name().equals(d.stage()))
            .map(s -> Map.entry(s.id().toString(), s.name()))
            .toList());
    model.addAttribute(
        "currentSubstage",
        Optional.ofNullable(labels.assignments().get(d.applicationId()))
            .flatMap(
                current ->
                    labels.substages().stream().filter(s -> s.id().equals(current)).findFirst())
            .map(s -> s.name())
            .orElse(null));
  }

  // BR-MATCH-02: cada dimensión con su explicación; sin desglose (puntaje pendiente), ninguna.
  private static List<Dimension> dimensions(ApplicantScoresPort.Breakdown breakdown) {
    if (breakdown == null) {
      return List.of();
    }
    return breakdown.dimensions().stream()
        .map(
            x ->
                new Dimension(
                    PipelineLabels.dimension(x.dimension()),
                    PipelineLabels.dimensionStatus(x.status()),
                    comparedScore(x),
                    Math.round(x.weight() * 100) + " %",
                    x.explanation()))
        .toList();
  }

  // Solo una dimensión comparada tiene puntaje; la que el candidato no declaró se excluye y se
  // renormaliza (ADR-0017), así que mostrarle un número sería engañoso.
  private static String comparedScore(ApplicantScoresPort.Dimension x) {
    return "AVAILABLE".equals(x.status()) ? Math.round(x.score() * 100) + " %" : "—";
  }

  private static long required(Long version) {
    if (version == null) {
      throw new ValidationFailedException(
          List.of(new com.usac.jobseeker.common.domain.error.FieldViolation(VERSION, "REQUIRED")));
    }
    return version;
  }

  private static <E extends Enum<E>> E parse(String raw, Class<E> type) {
    try {
      return Enum.valueOf(type, raw == null ? "" : raw.strip());
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(
          List.of(
              new com.usac.jobseeker.common.domain.error.FieldViolation(
                  type.getSimpleName(), "INVALID_VALUE")));
    }
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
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

  /** Una tarjeta del tablero, lista para mostrar. */
  record Card(
      UUID id,
      String name,
      String headline,
      boolean anonymized,
      String stageCode,
      String state,
      boolean active,
      String score,
      String reason,
      String substage) {

    static Card of(PipelineItem item, String substage) {
      ApplicantProfilesPort.Profile who = item.candidate();
      boolean active = "ACTIVE".equals(item.status());
      return new Card(
          item.applicationId(),
          who == null ? "Candidato" : who.fullName(),
          who == null ? null : who.headline(),
          who != null && who.anonymized(),
          item.stage(),
          active ? PipelineLabels.stage(item.stage()) : PipelineLabels.status(item.status()),
          active,
          PipelineLabels.score(item.score()),
          PipelineLabels.reason(item.rejectionReason()),
          substage);
    }
  }

  /** Un estado interno en la lista de gestión de la vacante. */
  record SubstageRow(UUID id, String stage, String name) {}

  /** Una columna del tablero. */
  record Column(String title, List<Card> cards) {}

  /** El detalle, ya con etiquetas. */
  record Detail(
      UUID id,
      UUID jobPostingId,
      String status,
      String stage,
      String stageLabel,
      String statusLabel,
      String reason,
      long version,
      String appliedOn) {

    static Detail of(ApplicationDetail d) {
      return new Detail(
          d.applicationId(),
          d.jobPostingId(),
          d.status(),
          d.stage(),
          PipelineLabels.stage(d.stage()),
          PipelineLabels.status(d.status()),
          PipelineLabels.reason(d.rejectionReason()),
          d.version(),
          PipelineLabels.day(d.appliedAt()));
    }
  }

  /** Una fila del desglose del puntaje (BR-MATCH-02). */
  record Dimension(String name, String status, String score, String weight, String explanation) {}

  /** Un paso del historial, con el motivo si fue un descarte. */
  record Step(String status, String stage, String reason, String by, String on) {}
}
