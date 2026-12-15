package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactCommand;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RequestCandidateContactUseCase;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La solicitud de contacto a un candidato sugerido (REQ-C-07, BR-VIS-12 y 13). */
@RestController
@Tag(name = "ats")
public class ContactRequestController {

  private final RequestCandidateContactUseCase request;

  public ContactRequestController(RequestCandidateContactUseCase request) {
    this.request = request;
  }

  /** A qué sugerido, por el identificador opaco que devuelve la lista de sugeridos. */
  @Schema(name = "ContactRequest")
  public record Body(UUID candidateProfileId) {}

  /** La solicitud creada. */
  @Schema(name = "ContactRequestSent")
  public record Sent(UUID invitationId) {}

  @PostMapping("/api/v1/ats/jobs/{jobId}/contact-requests")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Pedir contacto a un candidato sugerido",
      description =
          "Solo a un perfil que se me mostró como sugerido para esta vacante y que sigue"
              + " descubrible. El candidato decide: aceptar es postular, y solo entonces veo su"
              + " contacto en el pipeline. Una por candidato y vacante.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "Solicitud enviada.")
  @ApiResponse(
      responseCode = "429",
      description = "Cuota de contactos de las últimas 24 horas agotada (`QUOTA_EXCEEDED`).")
  @MoveResponses
  public Sent requestContact(
      Principal principal, @PathVariable UUID jobId, @RequestBody Body body) {
    if (body == null || body.candidateProfileId() == null) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("candidateProfileId", "REQUIRED")));
    }
    return new Sent(
        request.execute(
            new RequestCandidateContactCommand(
                AccountId.fromSubject(principal.getName()), jobId, body.candidateProfileId())));
  }
}
