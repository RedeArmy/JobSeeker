package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityCommand;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityResult;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Pedir la capacidad de reclutador (BR-ACCT-09). Siempre para la cuenta del token. */
@RestController
@Tag(name = "auth", description = "Cuenta y capacidades.")
public class RecruiterCapabilityController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final EnableRecruiterCapabilityUseCase capability;

  public RecruiterCapabilityController(EnableRecruiterCapabilityUseCase capability) {
    this.capability = capability;
  }

  /** La capacidad y la confianza actuales. */
  @Schema(name = "RecruiterCapability", description = "La capacidad de reclutador de la cuenta.")
  public record Response(
      @Schema(description = "Falso si ya la tenía.") boolean changed,
      @Schema(description = "`UNVERIFIED`, `VERIFIED` o `SUSPENDED`.")
          RecruiterVerification verification) {}

  @PostMapping("/api/v1/me/recruiter-capability")
  @Operation(
      summary = "Pedir la capacidad de reclutador",
      description =
          "La concede al momento y queda sin verificar (BR-ACCT-09 y 10): permite publicar con el"
              + " tope de una cuenta sin verificar, y la verificación la decide un operador.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "La capacidad quedó concedida o ya lo estaba.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "`INVALID_STATE`: la cuenta no está activa.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Response enable(Principal principal) {
    EnableRecruiterCapabilityResult result =
        capability.execute(
            new EnableRecruiterCapabilityCommand(
                new AccountId(UUID.fromString(principal.getName()))));
    return new Response(result.changed(), result.verification());
  }
}
