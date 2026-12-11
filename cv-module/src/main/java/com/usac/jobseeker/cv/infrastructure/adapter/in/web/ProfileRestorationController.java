package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileCommand;
import com.usac.jobseeker.cv.application.usecase.restorereportedprofile.RestoreReportedProfileUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Devolver a los sugeridos un perfil que un operador retiró tras una denuncia (TD-089, BR-MOD-05).
 * Delgado y sin lógica. Para quien no es operador la ruta responde `404` como si no existiera. El
 * operador sale del token.
 */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class ProfileRestorationController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final RestoreReportedProfileUseCase restoration;

  public ProfileRestorationController(RestoreReportedProfileUseCase restore) {
    this.restoration = restore;
  }

  @DeleteMapping("/api/v1/admin/moderation/profiles/{profileId}/removal")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Devolver a los sugeridos un perfil retirado por moderación (operadores)",
      description =
          "Quita el retiro y el perfil vuelve a lo que su dueño eligió: si él lo había puesto no"
              + " descubrible, sigue así. Queda auditado. Para quien no es operador responde `404`,"
              + " igual que si el perfil no estuviera retirado o no existiera.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "204", description = "El perfil volvió a los sugeridos.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "Quien llama no es operador, o el perfil no está retirado.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public void restore(Principal principal, @PathVariable String profileId) {
    boolean restored =
        restoration.execute(
            new RestoreReportedProfileCommand(
                new AccountId(UUID.fromString(principal.getName())), uuid(profileId)));
    if (!restored) {
      throw new NotFoundException();
    }
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
