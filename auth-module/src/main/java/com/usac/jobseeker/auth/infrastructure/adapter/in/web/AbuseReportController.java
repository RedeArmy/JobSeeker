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
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Denuncia de abuso (REQ-P-05). Cualquier cuenta denuncia una vacante o un perfil; solo los
 * operadores ven la cola y deciden, y para quien no lo es esas rutas responden `404` como si no
 * existieran. El denunciado nunca sabe quién denunció.
 */
@RestController
@Tag(name = "auth", description = "Cuenta e identidad (módulo auth).")
public class AbuseReportController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String BEARER = "bearer";
  private static final String ADMIN = "/api/v1/admin/moderation/reports";

  private final ReportAbuseUseCase reporting;
  private final ListAbuseReportsUseCase list;
  private final ResolveAbuseReportUseCase resolution;

  public AbuseReportController(
      ReportAbuseUseCase report, ListAbuseReportsUseCase list, ResolveAbuseReportUseCase resolve) {
    this.reporting = report;
    this.list = list;
    this.resolution = resolve;
  }

  @Schema(name = "AbuseReportRequest")
  public record Request(
      @Schema(allowableValues = {"JOB_POSTING", "PROFILE"}) String kind,
      @Schema(description = "El identificador de la vacante o del perfil.") UUID targetId,
      @Schema(allowableValues = {"FRAUD", "OFFENSIVE", "FALSE_DATA", "OTHER"}) String reason,
      @Schema(description = "Opcional, hasta 500 caracteres.") String note) {}

  @Schema(name = "AbuseReportReceived")
  public record Received(UUID id) {}

  @Schema(name = "AbuseReportItem")
  public record Item(
      UUID id,
      String kind,
      UUID targetId,
      String reason,
      String note,
      String status,
      Instant createdAt) {
    static Item of(AbuseReport r) {
      return new Item(
          r.id(),
          r.targetKind().name(),
          r.targetId(),
          r.reason().name(),
          r.note(),
          r.status().name(),
          r.createdAt());
    }
  }

  @Schema(name = "AbuseReportPage")
  public record Page(List<Item> content, int page, int size, boolean hasNext) {}

  @Schema(name = "AbuseReportResolution")
  public record Resolution(
      @Schema(allowableValues = {"DISMISSED", "ACTIONED"}) String decision,
      @Schema(description = "Opcional, hasta 500 caracteres; solo la ven los operadores.")
          String note) {}

  @PostMapping("/api/v1/moderation/reports")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Denunciar una vacante o un perfil",
      description =
          "Un operador la revisa. Repetir una denuncia abierta sobre lo mismo responde igual y no"
              + " suma. El denunciado no sabe quién denunció.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "202", description = "La denuncia quedó para revisión.")
  @ApiResponse(
      responseCode = "400",
      description = "El tipo, el motivo o la nota no son válidos (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de denuncias; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Received report(Principal principal, @RequestBody Request body) {
    return new Received(
        reporting
            .execute(
                new ReportAbuseCommand(
                    caller(principal),
                    option("kind", body.kind(), ReportTarget.class),
                    body.targetId() == null ? missing("targetId") : body.targetId(),
                    option("reason", body.reason(), ReportReason.class),
                    body.note()))
            .id());
  }

  @GetMapping(ADMIN)
  @Operation(
      summary = "La cola de denuncias (operadores)",
      description =
          "Las abiertas por omisión, las más antiguas primero. Para quien no es operador responde"
              + " `404`. Verla queda auditado.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "Una página de denuncias.")
  @ApiResponse(
      responseCode = "400",
      description = "El estado o la paginación no son válidos.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "Quien llama no es operador.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Page reports(
      Principal principal,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    var found =
        list.execute(
            new ListAbuseReportsQuery(
                caller(principal), option("status", status, ReportStatus.class), page, size));
    return new Page(found.reports().stream().map(Item::of).toList(), page, size, found.hasNext());
  }

  @PostMapping(ADMIN + "/{id}/resolution")
  @Operation(
      summary = "Descartar una denuncia o actuar sobre ella (operadores)",
      description =
          "`ACTIONED` retira el objetivo: una vacante se cierra. Solo una denuncia abierta, y de dos"
              + " operadores simultáneos gana uno (`409 INVALID_STATE` para el otro). Queda"
              + " auditado.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "Resuelta.")
  @ApiResponse(
      responseCode = "400",
      description = "La decisión o la nota no son válidas.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "Quien llama no es operador, o la denuncia no existe.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "Otra decisión se adelantó (`INVALID_STATE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resolve(Principal principal, @PathVariable String id, @RequestBody Resolution body) {
    resolution.execute(
        new ResolveAbuseReportCommand(
            caller(principal),
            uuid(id),
            option("decision", body.decision(), ReportStatus.class),
            body.note()));
  }

  private static <E extends Enum<E>> E option(String field, String raw, Class<E> type) {
    if (raw == null || raw.isBlank()) {
      return field.equals("status") ? null : missing(field);
    }
    try {
      return Enum.valueOf(type, raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "INVALID_VALUE")));
    }
  }

  private static <T> T missing(String field) {
    throw new ValidationFailedException(List.of(new FieldViolation(field, "REQUIRED")));
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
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
