package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateCommand;
import com.usac.jobseeker.ats.application.usecase.invitecandidate.InviteCandidateUseCase;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.ListPastCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.listpastcandidates.PastCandidate;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Volver a invitar a candidatos de procesos anteriores (BR-VIS-09 a 11). */
@RestController
@Tag(name = "ats")
public class RecontactController {

  private final ListPastCandidatesUseCase past;
  private final InviteCandidateUseCase invite;

  public RecontactController(ListPastCandidatesUseCase past, InviteCandidateUseCase invite) {
    this.past = past;
    this.invite = invite;
  }

  @GetMapping("/api/v1/ats/past-candidates")
  @Operation(
      summary = "Candidatos de mis procesos anteriores que puedo invitar",
      description =
          "Solo quienes hoy están abiertos a trabajar, son descubribles y no me han excluido, con"
              + " su nombre y titular actuales. Nada del proceso anterior ni su contacto.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Por nombre.")
  @MoveResponses
  public List<PastCandidate> pastCandidates(Principal principal) {
    return past.execute(caller(principal));
  }

  @PostMapping("/api/v1/ats/invitations")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Invitar a un candidato a una vacante de mi empresa",
      description =
          "El candidato decide; aceptar es postular, y solo entonces veo su contacto en el"
              + " pipeline (BR-VIS-10).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "Invitación enviada.")
  @MoveResponses
  public Sent inviteCandidate(Principal principal, @RequestBody Invite body) {
    if (body.candidateAccountId() == null || body.jobPostingId() == null) {
      List<FieldViolation> missing = new ArrayList<>();
      if (body.candidateAccountId() == null) {
        missing.add(new FieldViolation("candidateAccountId", "REQUIRED"));
      }
      if (body.jobPostingId() == null) {
        missing.add(new FieldViolation("jobPostingId", "REQUIRED"));
      }
      throw new ValidationFailedException(missing);
    }
    return new Sent(
        invite.execute(
            new InviteCandidateCommand(
                caller(principal), new AccountId(body.candidateAccountId()), body.jobPostingId())));
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  /** A quién y a qué vacante. */
  @Schema(name = "RecontactInvite")
  public record Invite(UUID candidateAccountId, UUID jobPostingId) {}

  /** La invitación creada. */
  @Schema(name = "RecontactSent")
  public record Sent(UUID invitationId) {}
}
