package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesQuery;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesUseCase;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesCommand;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * El mensaje que el reclutador deja para el candidato en cada columna de su vacante (REQ-R-06).
 * Delgado y sin lógica. Una vacante ajena es `404` (BR-VIS-03). El candidato lo ve dentro de la
 * aplicación, nunca en el correo (ADR-0022).
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class StageMessageController {

  private static final String BASE = "/api/v1/ats/jobs/{id}/stage-messages";

  private final ManageStageMessagesUseCase manage;
  private final ListStageMessagesUseCase list;

  public StageMessageController(ManageStageMessagesUseCase manage, ListStageMessagesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  @Schema(name = "StageMessageRequest")
  public record Body(
      @Schema(
              description = "De 1 a 500 caracteres, texto plano.",
              example = "Te escribiremos pronto.")
          String body) {}

  @GetMapping(BASE)
  @Operation(
      summary = "Los mensajes por columna de una vacante propia",
      description = "Un objeto con una entrada por cada columna que tiene mensaje.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los mensajes, por columna.")
  @MoveResponses
  public Map<String, String> messages(Principal principal, @PathVariable String id) {
    return named(list.execute(new ListStageMessagesQuery(caller(principal), uuid(id))));
  }

  @PutMapping(BASE + "/{stage}")
  @Operation(
      summary = "Dejar o cambiar el mensaje de una columna",
      description =
          "Solo texto plano. El candidato lo ve en su postulación mientras esté en esa columna; el"
              + " correo nunca lo lleva (ADR-0022).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los mensajes de la vacante.")
  @MoveResponses
  public Map<String, String> set(
      Principal principal,
      @PathVariable String id,
      @PathVariable String stage,
      @RequestBody Body body) {
    return named(
        manage.execute(
            new ManageStageMessagesCommand.Set(
                caller(principal), uuid(id), stage(stage), body.body())));
  }

  @DeleteMapping(BASE + "/{stage}")
  @Operation(
      summary = "Quitar el mensaje de una columna",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los mensajes que quedan.")
  @MoveResponses
  public Map<String, String> clear(
      Principal principal, @PathVariable String id, @PathVariable String stage) {
    return named(
        manage.execute(
            new ManageStageMessagesCommand.Clear(caller(principal), uuid(id), stage(stage))));
  }

  private static Map<String, String> named(Map<PipelineStage, String> messages) {
    Map<String, String> out = new LinkedHashMap<>();
    messages.forEach((stage, body) -> out.put(stage.name(), body));
    return out;
  }

  private static PipelineStage stage(String raw) {
    try {
      return PipelineStage.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(List.of(new FieldViolation("stage", "INVALID_VALUE")));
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
