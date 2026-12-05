package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.job.application.usecase.listjobinvitations.JobInvitation;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.MyEligibilityInvitation;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationCommand;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las invitaciones directas que saltan las reglas de elegibilidad (BR-ELIG-09 a 13). Invitar se
 * hace desde `ats`, porque el reclutador identifica al candidato por un sugerido suyo; aquí se
 * listan y se revocan, y el candidato ve las suyas.
 */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class JobInvitationController {

  private final ListJobInvitationsUseCase list;
  private final RevokeInvitationUseCase revocation;
  private final ListMyEligibilityInvitationsUseCase mine;

  public JobInvitationController(
      ListJobInvitationsUseCase list,
      RevokeInvitationUseCase revoke,
      ListMyEligibilityInvitationsUseCase mine) {
    this.list = list;
    this.revocation = revoke;
    this.mine = mine;
  }

  @GetMapping("/api/v1/job/postings/{id}/invitations")
  @Operation(
      summary = "Ver a quién invitó el dueño a postular pese a las reglas",
      description = "Cada invitación con el perfil opaco del candidato, nunca su cuenta.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las invitaciones vigentes.")
  @JobWriteResponses
  public List<JobInvitation> invitations(Principal principal, @PathVariable String id) {
    return list.execute(new ListJobInvitationsQuery(caller(principal), postingId(id)));
  }

  @DeleteMapping("/api/v1/job/postings/{id}/invitations/{candidateProfileId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Revocar una invitación directa",
      description =
          "No es retroactivo: una postulación ya enviada se conserva (BR-ELIG-13). Desde ahora"
              + " las reglas vuelven a aplicarse a ese candidato.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "204", description = "Revocada.")
  @JobWriteResponses
  public void revoke(
      Principal principal, @PathVariable String id, @PathVariable String candidateProfileId) {
    revocation.execute(
        new RevokeInvitationCommand(
            caller(principal), postingId(id), postingId(candidateProfileId).value()));
  }

  @GetMapping("/api/v1/job/invitations/mine")
  @Operation(
      summary = "Mis invitaciones directas a postular",
      description =
          "Vacantes publicadas a las que un reclutador te invitó aunque no cumplas todas sus"
              + " reglas de elegibilidad (BR-VIS-08).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las invitaciones vigentes.")
  @JobWriteResponses
  public List<MyEligibilityInvitation> myInvitations(Principal principal) {
    return mine.execute(new ListMyEligibilityInvitationsQuery(caller(principal)));
  }
}
