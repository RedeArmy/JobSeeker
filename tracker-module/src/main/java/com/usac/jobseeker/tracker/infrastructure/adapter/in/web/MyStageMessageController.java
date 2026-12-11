package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.usecase.getmystagemessage.GetMyStageMessageQuery;
import com.usac.jobseeker.tracker.application.usecase.getmystagemessage.GetMyStageMessageUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * El mensaje que el reclutador dejó para la columna en que está mi postulación (REQ-R-06). Solo
 * lectura, y solo de las propias. Texto plano: quien lo muestra no lo interpreta.
 */
@RestController
@Tag(name = "tracker", description = "Seguimiento de postulaciones del candidato (módulo tracker).")
public class MyStageMessageController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final GetMyStageMessageUseCase get;

  public MyStageMessageController(GetMyStageMessageUseCase get) {
    this.get = get;
  }

  @Schema(name = "MyStageMessage")
  public record Response(
      @Schema(
              description =
                  "Nulo si la columna no tiene mensaje o la postulación ya no está en proceso.")
          String message) {}

  @GetMapping("/api/v1/tracker/applications/{id}/stage-message")
  @Operation(
      summary = "El mensaje del reclutador para mi columna actual",
      description = "Texto plano. Solo mientras la postulación esté en proceso.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "El mensaje, o nulo.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "El identificador no es válido.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Response message(Principal principal, @PathVariable String id) {
    return new Response(
        get.execute(
                new GetMyStageMessageQuery(
                    new AccountId(UUID.fromString(principal.getName())), uuid(id)))
            .orElse(null));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
