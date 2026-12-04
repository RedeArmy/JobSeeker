package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listmyinvitations.ListMyInvitationsUseCase;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.respondinvitation.RespondInvitationUseCase;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las invitaciones del candidato (BR-VIS-10). `tracker` no escribe nada: responde `ats`, que al
 * aceptar crea la postulación.
 */
@RestController
@Tag(name = "tracker")
public class InvitationController {

  private static final String ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String BASE = "/api/v1/tracker/invitations";

  private final ListMyInvitationsUseCase list;
  private final RespondInvitationUseCase respond;

  public InvitationController(ListMyInvitationsUseCase list, RespondInvitationUseCase respond) {
    this.list = list;
    this.respond = respond;
  }

  @GetMapping(BASE)
  @Operation(
      summary = "Mis invitaciones pendientes",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Las más recientes primero.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de candidato.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Límite de peticiones superado.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public List<InvitationView> myInvitations(Principal principal) {
    return list.execute(caller(principal)).stream()
        .map(
            i ->
                new InvitationView(
                    i.invitationId(), i.jobPostingId(), i.createdAt().toString(), i.origin()))
        .toList();
  }

  @PostMapping(BASE + "/{id}/acceptance")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Aceptar una invitación",
      description = "Es postular a la vacante, con las mismas reglas.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "La postulación creada.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no puede postular.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No es tu invitación o ya se respondió.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "La vacante ya no recibe, o ya postulaste.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Límite de peticiones superado.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public Accepted acceptInvitation(Principal principal, @PathVariable String id) {
    return new Accepted(
        respond
            .execute(new RespondInvitationCommand(caller(principal), uuid(id), true))
            .orElseThrow());
  }

  @PostMapping(BASE + "/{id}/rejection")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Rechazar una invitación", security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "204", description = "Rechazada.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no puede actuar.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No es tu invitación o ya se respondió.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Límite de peticiones superado.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public void rejectInvitation(Principal principal, @PathVariable String id) {
    respond.execute(new RespondInvitationCommand(caller(principal), uuid(id), false));
  }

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

  @Schema(name = "TrackerInvitation")
  public record InvitationView(
      UUID invitationId,
      UUID jobPostingId,
      String createdAt,
      @Schema(
              description =
                  "`RECONTACT` (un proceso anterior, BR-VIS-10) o `SUGGESTION` (salió entre los"
                      + " sugeridos de la vacante, BR-VIS-12).")
          String origin) {}

  @Schema(name = "InvitationAccepted")
  public record Accepted(UUID applicationId) {}
}
