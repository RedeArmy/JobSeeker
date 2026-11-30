package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;
import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.target;

import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsUseCase;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipCommand;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * El canal del operador sobre las pertenencias (BR-ACCT-12 y 14, ADR-0029): para quien no es
 * operador responde `404`, como si no existiera.
 */
@RestController
@Tag(name = "auth")
public class CompanyReviewController {

  private static final String BASE = "/api/v1/admin/company-memberships";
  private static final String ONE = BASE + "/{accountId}";
  private static final String BEARER = "bearer";
  private static final String DONE = "204";

  private final ListPendingMembershipsUseCase pending;
  private final ReviewCompanyMembershipUseCase review;

  public CompanyReviewController(
      ListPendingMembershipsUseCase pending, ReviewCompanyMembershipUseCase review) {
    this.pending = pending;
    this.review = review;
  }

  @GetMapping(BASE)
  @Operation(
      summary = "Solicitudes de pertenencia pendientes",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "Las más antiguas primero.")
  @CompanyResponses
  public List<PendingMembership> pendingMemberships(Principal principal) {
    return pending.execute(caller(principal)).stream()
        .map(
            m ->
                new PendingMembership(
                    m.account().toString(), m.companyName(), m.requestedAt().toString()))
        .toList();
  }

  @PostMapping(ONE + "/approval")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Aprobar la pertenencia",
      description = "Crea la empresa si no existe con ese nombre.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Miembro activo.")
  @CompanyResponses
  public void approveMembership(Principal principal, @PathVariable String accountId) {
    decide(principal, accountId, ReviewCompanyMembershipCommand.Decision.APPROVE);
  }

  @PostMapping(ONE + "/rejection")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Rechazar la solicitud", security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Rechazada.")
  @CompanyResponses
  public void rejectMembership(Principal principal, @PathVariable String accountId) {
    decide(principal, accountId, ReviewCompanyMembershipCommand.Decision.REJECT);
  }

  @PostMapping(ONE + "/removal")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Retirar a un miembro",
      description = "Como si dejara la empresa: sus vacantes pasan al respaldo o se cierran.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Retirado.")
  @CompanyResponses
  public void removeMember(Principal principal, @PathVariable String accountId) {
    decide(principal, accountId, ReviewCompanyMembershipCommand.Decision.REMOVE);
  }

  private void decide(
      Principal principal, String account, ReviewCompanyMembershipCommand.Decision decision) {
    review.execute(
        new ReviewCompanyMembershipCommand(caller(principal), target(account), decision));
  }

  /** Una solicitud pendiente. */
  @Schema(name = "PendingMembership")
  public record PendingMembership(String accountId, String companyName, String requestedAt) {}
}
