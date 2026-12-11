package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsQuery;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.PipelineItem;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Las acciones en lote del tablero (REQ-R-05, BR-TRACK-08, TD-088). Tres pasos y un solo lugar:
 * elegir postulaciones y acción, **confirmar** diciendo cuántas se afectan, y ver el resultado de
 * **cada** una. Se carga con `hx-get` dentro del tablero y, con la bandera
 * `bulk-application-actions` apagada para quien mira, no pinta nada (ADR-0033). Lo que llega del
 * formulario nunca se refleja: los nombres y los textos salen de la lectura del servidor.
 */
@Controller
public class BulkScreenController {

  private static final String BASE = "/app/jobs/{id}/bulk";
  private static final String JOB_ID = "jobId";
  private static final String ACTION_FIELD = "action";
  private static final String SECTION_VIEW = "ats/bulk :: section";
  private static final String CONFIRM = "ats/bulk :: confirm";
  private static final String RESULT = "ats/bulk :: result";

  static final Map<BulkChangeApplicationsUseCase.Result, String> OUTCOMES =
      Map.of(
          BulkChangeApplicationsUseCase.Result.OK, "Hecho",
          BulkChangeApplicationsUseCase.Result.STALE_STATE, "Cambió mientras decidías: revísala",
          BulkChangeApplicationsUseCase.Result.INVALID_TRANSITION, "No se puede hacer en su estado",
          BulkChangeApplicationsUseCase.Result.INVALID_STATE, "La vacante no lo permite",
          BulkChangeApplicationsUseCase.Result.NOT_FOUND, "No se encontró",
          BulkChangeApplicationsUseCase.Result.INVALID, "Dato no válido");

  private final ListJobApplicationsUseCase list;
  private final BulkChangeApplicationsUseCase bulk;
  private final FeatureFlagsPort flags;

  public BulkScreenController(
      ListJobApplicationsUseCase list, BulkChangeApplicationsUseCase bulk, FeatureFlagsPort flags) {
    this.list = list;
    this.bulk = bulk;
    this.flags = flags;
  }

  /** Una postulación elegible, con la versión que se leyó. */
  public record Candidate(String value, String name, String stage) {}

  /** Lo que pasó con una postulación, ya en palabras. */
  public record Line(String name, String outcome, boolean ok) {}

  @GetMapping(BASE)
  String section(Principal principal, @PathVariable("id") String id, Model model) {
    AccountId recruiter = caller(principal);
    UUID job = uuid(id);
    boolean enabled = flags.isEnabledFor(FeatureFlags.BULK_APPLICATION_ACTIONS, recruiter);
    model.addAttribute("enabled", enabled);
    model.addAttribute(JOB_ID, job);
    if (enabled) {
      model.addAttribute(
          "candidates",
          candidates(recruiter, job).stream().map(BulkScreenController::candidate).toList());
      model.addAttribute(
          "stages",
          PipelineLabels.COLUMNS.stream().map(c -> Map.entry(c, PipelineLabels.stage(c))).toList());
      model.addAttribute("reasons", PipelineLabels.REASONS);
    }
    return SECTION_VIEW;
  }

  @PostMapping(BASE + "/preview")
  String preview(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "item", required = false) List<String> items,
      @RequestParam(name = ACTION_FIELD, required = false) String action,
      @RequestParam(name = "stage", required = false) String stage,
      @RequestParam(name = "reason", required = false) String reason,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID job = uuid(id);
    requireEnabled(recruiter);
    model.addAttribute(JOB_ID, job);
    List<String> chosen = items == null ? List.of() : items;
    BulkChangeApplicationsCommand.Action parsed = action(action, stage, reason);
    if (parsed == null
        || chosen.isEmpty()
        || chosen.size() > BulkChangeApplicationsCommand.MAX_ITEMS) {
      model.addAttribute(
          "error",
          "Elige entre 1 y "
              + BulkChangeApplicationsCommand.MAX_ITEMS
              + " postulaciones y una acción completa (la columna, o el motivo del descarte).");
      return section(principal, id, model);
    }
    model.addAttribute("count", chosen.size());
    model.addAttribute("what", describe(parsed));
    model.addAttribute("items", chosen);
    model.addAttribute(ACTION_FIELD, action.strip().toUpperCase(Locale.ROOT));
    model.addAttribute("stage", stage == null ? "" : stage.strip().toUpperCase(Locale.ROOT));
    model.addAttribute("reason", reason == null ? "" : reason.strip().toUpperCase(Locale.ROOT));
    return CONFIRM;
  }

  @PostMapping(BASE + "/apply")
  String apply(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "item", required = false) List<String> items,
      @RequestParam(name = ACTION_FIELD, required = false) String action,
      @RequestParam(name = "stage", required = false) String stage,
      @RequestParam(name = "reason", required = false) String reason,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID job = uuid(id);
    requireEnabled(recruiter);
    BulkChangeApplicationsCommand.Action parsed = action(action, stage, reason);
    if (parsed == null) {
      throw new ValidationFailedException(
          List.of(
              new com.usac.jobseeker.common.domain.error.FieldViolation(ACTION_FIELD, "REQUIRED")));
    }
    Map<UUID, String> names = new HashMap<>();
    candidates(recruiter, job).forEach(i -> names.put(i.applicationId(), nameOf(i)));
    List<BulkChangeApplicationsCommand.Item> chosen = new ArrayList<>();
    for (String raw : items == null ? List.<String>of() : items) {
      chosen.add(parseItem(raw));
    }
    List<Line> lines =
        bulk.execute(new BulkChangeApplicationsCommand(recruiter, job, parsed, chosen)).stream()
            .map(
                o ->
                    new Line(
                        names.getOrDefault(o.applicationId(), "Candidato"),
                        OUTCOMES.get(o.result()),
                        o.result() == BulkChangeApplicationsUseCase.Result.OK))
            .toList();
    model.addAttribute(JOB_ID, job);
    model.addAttribute("lines", lines);
    model.addAttribute("done", lines.stream().filter(Line::ok).count());
    model.addAttribute("total", lines.size());
    return RESULT;
  }

  // Lo que se hará, en palabras, para la confirmación; el descarte avisa que el candidato no lo ve.
  private static String describe(BulkChangeApplicationsCommand.Action action) {
    return switch (action) {
      case BulkChangeApplicationsCommand.Action.Move(var stage) ->
          "mover a «" + PipelineLabels.stage(stage.name()) + "»";
      case BulkChangeApplicationsCommand.Action.Reject(var reason) ->
          "descartar con el motivo «"
              + PipelineLabels.reason(reason.name())
              + "» (el candidato no lo verá)";
    };
  }

  private void requireEnabled(AccountId recruiter) {
    if (!flags.isEnabledFor(FeatureFlags.BULK_APPLICATION_ACTIONS, recruiter)) {
      throw new NotFoundException();
    }
  }

  private List<PipelineItem> candidates(AccountId recruiter, UUID job) {
    return list.execute(
            new ListJobApplicationsQuery(
                recruiter,
                job,
                ApplicationStatus.ACTIVE,
                null,
                null,
                ListJobApplicationsQuery.Sort.DATE,
                0,
                ListJobApplicationsQuery.MAX_SIZE))
        .content();
  }

  private static Candidate candidate(PipelineItem item) {
    return new Candidate(
        item.applicationId() + ":" + item.version(),
        nameOf(item),
        PipelineLabels.stage(item.stage()));
  }

  private static String nameOf(PipelineItem item) {
    return item.candidate() == null ? "Candidato" : item.candidate().fullName();
  }

  // «identificador:versión»; algo que no lo sea es un dato torcido del formulario, no un error 500.
  private static BulkChangeApplicationsCommand.Item parseItem(String raw) {
    int cut = raw.indexOf(':');
    UUID application = cut > 0 ? uuidOrNull(raw.substring(0, cut)) : null;
    Long version = cut > 0 ? longOrNull(raw.substring(cut + 1)) : null;
    if (application == null || version == null) {
      throw new ValidationFailedException(
          List.of(new com.usac.jobseeker.common.domain.error.FieldViolation("item", "INVALID")));
    }
    return new BulkChangeApplicationsCommand.Item(application, version);
  }

  private static UUID uuidOrNull(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  private static Long longOrNull(String raw) {
    try {
      return Long.parseLong(raw);
    } catch (NumberFormatException _) {
      return null;
    }
  }

  // Nulo si la acción está incompleta o no es una de las dos conocidas.
  private static BulkChangeApplicationsCommand.Action action(
      String action, String stage, String reason) {
    String kind = action == null ? "" : action.strip().toUpperCase(Locale.ROOT);
    try {
      if ("MOVE".equals(kind) && stage != null) {
        return new BulkChangeApplicationsCommand.Action.Move(
            PipelineStage.valueOf(stage.strip().toUpperCase(Locale.ROOT)));
      }
      if ("REJECT".equals(kind) && reason != null) {
        return new BulkChangeApplicationsCommand.Action.Reject(
            RejectionReason.valueOf(reason.strip().toUpperCase(Locale.ROOT)));
      }
    } catch (IllegalArgumentException _) {
      return null;
    }
    return null;
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
