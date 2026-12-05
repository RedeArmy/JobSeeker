package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationUseCase;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantedInvitation;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** La invitación directa a un sugerido, que salta las reglas de elegibilidad (BR-ELIG-09 a 12). */
@RestController
@Tag(name = "ats")
public class DirectInvitationController {

  private final GrantDirectInvitationUseCase grant;

  public DirectInvitationController(GrantDirectInvitationUseCase grant) {
    this.grant = grant;
  }

  /** A qué sugerido, por el identificador opaco que devuelve la lista de sugeridos. */
  @Schema(name = "DirectInvitationRequest")
  public record Body(UUID candidateProfileId) {}

  /** La invitación vigente. */
  @Schema(name = "DirectInvitation")
  public record Granted(UUID invitationId) {}

  @PostMapping("/api/v1/ats/jobs/{jobId}/eligibility-invitations")
  @Operation(
      summary = "Invitar a un sugerido a postular pese a las reglas de elegibilidad",
      description =
          "Salta todas las reglas activas de esta vacante para ese candidato y para ninguna otra"
              + " (BR-ELIG-10). Solo a un perfil que se me mostró como sugerido y sigue"
              + " descubrible, en una vacante mía publicada. Repetirla no avisa otra vez: responde"
              + " `200` con la vigente.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(
      responseCode = "201",
      description = "Invitación creada; el candidato recibe un aviso.")
  @ApiResponse(responseCode = "200", description = "Ya estaba invitado.")
  @MoveResponses
  public ResponseEntity<Granted> invite(
      Principal principal, @PathVariable UUID jobId, @RequestBody Body body) {
    if (body == null || body.candidateProfileId() == null) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("candidateProfileId", "REQUIRED")));
    }
    GrantedInvitation granted =
        grant.execute(
            new GrantDirectInvitationCommand(
                AccountId.fromSubject(principal.getName()), jobId, body.candidateProfileId()));
    return ResponseEntity.status(granted.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(new Granted(granted.invitationId()));
  }
}
