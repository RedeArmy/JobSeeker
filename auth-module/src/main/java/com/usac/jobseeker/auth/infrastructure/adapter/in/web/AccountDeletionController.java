package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.DeletionScheduled;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pedir la eliminación de la propia cuenta por la API (BR-DATA-02, tdd/account-lifecycle.md §5).
 * Responde `202`: la cuenta queda suspendida y la anonimización ocurre al vencer el plazo, no
 * ahora.
 */
@RestController
@Tag(name = "auth")
public class AccountDeletionController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final RequestAccountDeletionUseCase request;

  public AccountDeletionController(RequestAccountDeletionUseCase request) {
    this.request = request;
  }

  @PostMapping("/api/v1/me/deletion-request")
  @Operation(
      summary = "Pedir la eliminación de mi cuenta",
      description =
          "La cuenta queda suspendida durante el plazo de gracia (30 días por defecto, BR-DATA-04):"
              + " no actúa ni se descubre, y sus datos siguen intactos. Volver a iniciar sesión en"
              + " la web lo cancela. Al vencer, sus datos personales se anonimizan, la identidad se"
              + " borra en Clavaris y se conservan las postulaciones que recibieron los reclutadores"
              + " (BR-DATA-05 y 06).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "202", description = "Solicitud registrada, con su plazo.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description =
          "La cuenta ya está en eliminación (`ACCOUNT_PENDING_DELETION`) o no puede actuar.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "Otra petición cambió el estado de la cuenta a la vez (`STALE_STATE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ResponseEntity<DeletionRequestResponse> requestDeletion(Principal principal) {
    // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
    AccountId caller = new AccountId(UUID.fromString(principal.getName()));
    DeletionScheduled scheduled = request.execute(new RequestAccountDeletionCommand(caller));
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(DeletionRequestResponse.from(scheduled));
  }

  /** La solicitud registrada. */
  @Schema(name = "DeletionRequest", description = "Una solicitud de eliminación de cuenta.")
  public record DeletionRequestResponse(
      @Schema(description = "Siempre `PENDING_DELETION`.") String status,
      @Schema(description = "Cuándo se pidió, en UTC (ISO-8601).") String requestedAt,
      @Schema(
              description =
                  "Cuándo se anonimizará si no se cancela; hasta entonces, iniciar sesión en la"
                      + " web la cancela.")
          String scheduledAnonymizationAt) {

    static DeletionRequestResponse from(DeletionScheduled scheduled) {
      return new DeletionRequestResponse(
          "PENDING_DELETION",
          scheduled.requestedAt().toString(),
          scheduled.scheduledAnonymizationAt().toString());
    }
  }
}
