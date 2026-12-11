package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsQuery;
import com.usac.jobseeker.auth.application.usecase.listabusereports.ListAbuseReportsUseCase;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseCommand;
import com.usac.jobseeker.auth.application.usecase.reportabuse.ReportAbuseUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportCommand;
import com.usac.jobseeker.auth.application.usecase.resolveabusereport.ResolveAbuseReportUseCase;
import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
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
 * Denunciar una vacante o un perfil y la cola de revisión de los operadores (REQ-P-05). Formularios
 * normales: la cola se vuelve a leer completa tras cada decisión. Para quien no es operador la cola
 * no existe (`404`). Nada de lo que llega en la URL se refleja: los motivos y los tipos se traducen
 * a textos propios.
 */
@Controller
public class AbuseReportScreenController {

  private static final String QUEUE_PATH = "/app/operator/reports";

  static final Map<String, String> REASONS =
      Map.of(
          "FRAUD", "Fraude o estafa",
          "OFFENSIVE", "Contenido ofensivo",
          "FALSE_DATA", "Datos falsos",
          "OTHER", "Otro motivo");

  private final ReportAbuseUseCase reporting;
  private final ListAbuseReportsUseCase list;
  private final ResolveAbuseReportUseCase resolution;

  public AbuseReportScreenController(
      ReportAbuseUseCase report, ListAbuseReportsUseCase list, ResolveAbuseReportUseCase resolve) {
    this.reporting = report;
    this.list = list;
    this.resolution = resolve;
  }

  /** Una denuncia como se muestra al operador. */
  public record Row(UUID id, String kind, UUID target, String reason, String note, String on) {}

  @GetMapping("/app/report")
  String form(
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "target", required = false) String target,
      Model model) {
    ReportTarget parsed = kind(kind);
    model.addAttribute("kind", parsed == null ? null : parsed.name());
    model.addAttribute(
        "kindLabel", parsed == ReportTarget.PROFILE ? "este perfil" : "esta vacante");
    model.addAttribute("target", uuidOrNull(target));
    model.addAttribute(
        "reasons", REASONS.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList());
    return "auth/report";
  }

  @PostMapping("/app/report")
  String send(
      Principal principal,
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "target", required = false) String target,
      @RequestParam(name = "reason", required = false) String reason,
      @RequestParam(name = "note", required = false) String note,
      Model model) {
    try {
      reporting.execute(
          new ReportAbuseCommand(
              caller(principal),
              required(kind(kind)),
              required(uuidOrNull(target)),
              required(reason(reason)),
              note));
    } catch (ValidationFailedException _) {
      form(kind, target, model);
      model.addAttribute(
          "error", "Revisa el motivo y que la nota tenga como máximo 500 caracteres.");
      return "auth/report";
    }
    return "auth/report-received";
  }

  @GetMapping(QUEUE_PATH)
  String queue(
      Principal principal,
      @RequestParam(name = "status", required = false) String status,
      Model model) {
    ReportStatus shown = status(status);
    var page = list.execute(new ListAbuseReportsQuery(caller(principal), shown, 0, 50));
    model.addAttribute("status", shown.name());
    model.addAttribute(
        "reports", page.reports().stream().map(AbuseReportScreenController::row).toList());
    model.addAttribute("hasNext", page.hasNext());
    return "auth/operator-reports";
  }

  @PostMapping(QUEUE_PATH + "/{id}/resolution")
  String decide(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "decision", required = false) String decision,
      @RequestParam(name = "note", required = false) String note) {
    ReportStatus decided = status(decision);
    resolution.execute(
        new ResolveAbuseReportCommand(caller(principal), uuidOrNotFound(id), decided, note));
    return "redirect:" + QUEUE_PATH;
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "auth/metrics-not-found";
  }

  private static Row row(AbuseReport r) {
    return new Row(
        r.id(),
        r.targetKind() == ReportTarget.PROFILE ? "Perfil" : "Vacante",
        r.targetId(),
        REASONS.get(r.reason().name()),
        r.note(),
        r.createdAt().toString().substring(0, 10));
  }

  private static ReportTarget kind(String raw) {
    try {
      return raw == null ? null : ReportTarget.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  private static ReportReason reason(String raw) {
    try {
      return raw == null ? null : ReportReason.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  // Sin un estado válido se muestra la cola abierta; una decisión inválida se rechaza en el caso de
  // uso.
  private static ReportStatus status(String raw) {
    try {
      return raw == null
          ? ReportStatus.OPEN
          : ReportStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      return ReportStatus.OPEN;
    }
  }

  private static <T> T required(T value) {
    if (value == null) {
      throw new ValidationFailedException(
          List.of(new com.usac.jobseeker.common.domain.error.FieldViolation("report", "REQUIRED")));
    }
    return value;
  }

  private static UUID uuidOrNull(String raw) {
    try {
      return raw == null ? null : UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  private static UUID uuidOrNotFound(String raw) {
    UUID parsed = uuidOrNull(raw);
    if (parsed == null) {
      throw new NotFoundException();
    }
    return parsed;
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
