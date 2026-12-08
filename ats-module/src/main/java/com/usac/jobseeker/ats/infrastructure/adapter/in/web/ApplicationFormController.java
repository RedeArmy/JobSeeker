package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormQuery;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormUseCase;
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
 * El formulario que se llena al postular, junto al envío en `ats`. Las preguntas y el prellenado
 * son de `job`; aquí solo se exponen (TDD de ats y tracker §10.6).
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class ApplicationFormController {

  private final PrefillApplicationFormUseCase prefill;

  public ApplicationFormController(PrefillApplicationFormUseCase prefill) {
    this.prefill = prefill;
  }

  @GetMapping("/api/v1/ats/jobs/{id}/application-form")
  @Operation(
      summary = "Formulario de postulación de una vacante",
      description =
          "Las preguntas en orden, con lo que el perfil del candidato ya responde (BR-APPQ-05) y la"
              + " huella que el envío debe repetir (BR-APPQ-13). Sin preguntas, se postula sin"
              + " cuerpo.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "El formulario.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = "#/components/schemas/ErrorEnvelope")))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = "#/components/schemas/ErrorEnvelope")))
  @ApiResponse(
      responseCode = "404",
      description =
          "La vacante no existe o no es visible para el candidato (BR-JOB-11, BR-ELIG-04).",
      content = @Content(schema = @Schema(ref = "#/components/schemas/ErrorEnvelope")))
  public ApplicationFormContract.Form applicationForm(
      Principal principal, @PathVariable String id) {
    UUID job;
    try {
      job = UUID.fromString(id);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
    return ApplicationFormContract.Form.of(
        prefill.execute(
            new PrefillApplicationFormQuery(AccountId.fromSubject(principal.getName()), job)));
  }
}
