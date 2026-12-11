package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsCommand;
import com.usac.jobseeker.ats.application.usecase.bulkchangeapplications.BulkChangeApplicationsUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mover o descartar varias postulaciones de una vacante propia (REQ-R-05). Delgado y sin lógica. La
 * respuesta lleva el resultado de **cada** postulación: nunca un éxito global.
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class BulkApplicationsController {

  private final BulkChangeApplicationsUseCase bulk;

  public BulkApplicationsController(BulkChangeApplicationsUseCase bulk) {
    this.bulk = bulk;
  }

  @Schema(name = "BulkItem")
  public record Item(UUID applicationId, Long version) {}

  @Schema(name = "BulkChangeRequest")
  public record Request(
      @Schema(allowableValues = {"MOVE", "REJECT"}) String action,
      @Schema(
              description = "Solo con `MOVE`.",
              allowableValues = {"NEW", "REVIEW", "INTERVIEW", "OFFER"})
          String stage,
      @Schema(
              description = "Solo con `REJECT`; nunca lo ve el candidato.",
              allowableValues = {"NOT_A_FIT", "POSITION_FILLED", "CANDIDATE_UNRESPONSIVE", "OTHER"})
          String reason,
      @Schema(description = "De 1 a 50, sin repetidas; cada una con la versión que se leyó.")
          List<Item> items) {}

  @Schema(name = "BulkOutcome")
  public record Outcome(UUID applicationId, String result) {}

  @PostMapping("/api/v1/ats/jobs/{id}/applications/bulk")
  @Operation(
      summary = "Mover o descartar varias postulaciones de una vacante propia",
      description =
          "Hasta 50, de **una** vacante. Cada una se procesa como si fuera sola: su versión, su"
              + " historial, su evento y su aviso al candidato. Una que falla (`STALE_STATE`,"
              + " `INVALID_TRANSITION`…) no detiene las demás: la respuesta trae el resultado de"
              + " cada una. Detrás de la bandera `bulk-application-actions`: apagada, responde"
              + " `404`.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "El resultado de cada postulación.")
  @MoveResponses
  public List<Outcome> change(
      Principal principal, @PathVariable String id, @RequestBody Request body) {
    return bulk
        .execute(
            new BulkChangeApplicationsCommand(
                caller(principal), uuid(id), action(body), items(body)))
        .stream()
        .map(o -> new Outcome(o.applicationId(), o.result().name()))
        .toList();
  }

  private static BulkChangeApplicationsCommand.Action action(Request body) {
    String kind = body.action() == null ? "" : body.action().strip().toUpperCase(Locale.ROOT);
    return switch (kind) {
      case "MOVE" ->
          new BulkChangeApplicationsCommand.Action.Move(
              option("stage", body.stage(), PipelineStage.class));
      case "REJECT" ->
          new BulkChangeApplicationsCommand.Action.Reject(
              option("reason", body.reason(), RejectionReason.class));
      default ->
          throw new ValidationFailedException(
              List.of(new FieldViolation("action", kind.isEmpty() ? "REQUIRED" : "INVALID_VALUE")));
    };
  }

  private static List<BulkChangeApplicationsCommand.Item> items(Request body) {
    if (body.items() == null) {
      return List.of();
    }
    return body.items().stream()
        .map(
            i -> {
              if (i == null || i.applicationId() == null || i.version() == null) {
                throw new ValidationFailedException(
                    List.of(new FieldViolation("items", "INVALID")));
              }
              return new BulkChangeApplicationsCommand.Item(i.applicationId(), i.version());
            })
        .toList();
  }

  private static <E extends Enum<E>> E option(String field, String raw, Class<E> type) {
    if (raw == null || raw.isBlank()) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "REQUIRED")));
    }
    try {
      return Enum.valueOf(type, raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "INVALID_VALUE")));
    }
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
