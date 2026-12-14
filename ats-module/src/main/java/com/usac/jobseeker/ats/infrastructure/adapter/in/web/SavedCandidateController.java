package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.CompanyHistory;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.SavedCandidate;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Candidatos guardados (ADR-0035 §8) e historial de la empresa (§5), detrás de
 * `talent-discovery-identity`: apagada, `404`. El reclutador sale del token.
 */
@RestController
@Tag(name = "ats", description = "Pipeline del reclutador (módulo ats).")
public class SavedCandidateController {

  private static final String BEARER = "bearer";
  private static final String SAVED_PATH = "/api/v1/ats/saved-candidates";
  private static final String COMPANY_HISTORY = "/api/v1/ats/company-history";

  private final ManageSavedCandidatesUseCase saved;
  private final GetCompanyHistoryUseCase companyHistory;

  public SavedCandidateController(
      ManageSavedCandidatesUseCase saved, GetCompanyHistoryUseCase companyHistory) {
    this.saved = saved;
    this.companyHistory = companyHistory;
  }

  /** Un sugerido (`jobPostingId` y `candidateProfileId`) o una postulación (`applicationId`). */
  public record SaveRequest(String jobPostingId, String candidateProfileId, String applicationId) {}

  public record SavedResponse(UUID id) {}

  public record SavedList(List<SavedCandidate> candidates) {}

  @PostMapping(SAVED_PATH)
  @SavedResponses
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Guardar un candidato",
      description = "Desde un sugerido mostrado o desde una postulación propia; es idempotente.",
      security = @SecurityRequirement(name = BEARER))
  public SavedResponse save(Principal principal, @RequestBody SaveRequest request) {
    AccountId recruiter = caller(principal);
    if (request.applicationId() != null) {
      return new SavedResponse(saved.saveApplicant(recruiter, id(request.applicationId())));
    }
    if (request.jobPostingId() == null || request.candidateProfileId() == null) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("candidateProfileId", "REQUIRED")));
    }
    return new SavedResponse(
        saved.saveSuggested(
            recruiter, id(request.jobPostingId()), id(request.candidateProfileId())));
  }

  @GetMapping(SAVED_PATH)
  @SavedResponses
  @Operation(
      summary = "Mis candidatos guardados",
      description = "Nombre y titular, sin contacto. No incluye a quien hoy está oculto.",
      security = @SecurityRequirement(name = BEARER))
  public SavedList list(Principal principal) {
    return new SavedList(saved.list(caller(principal)));
  }

  @DeleteMapping(SAVED_PATH + "/{savedId}")
  @SavedResponses
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Quitar un guardado", security = @SecurityRequirement(name = BEARER))
  public void remove(Principal principal, @PathVariable String savedId) {
    saved.remove(caller(principal), id(savedId));
  }

  @GetMapping(COMPANY_HISTORY)
  @SavedResponses
  @Operation(
      summary = "Historial de mi empresa con un candidato",
      description =
          "Por un sugerido, un guardado (`savedId`) o una postulación (`applicationId`). Cada"
              + " lectura queda auditada.",
      security = @SecurityRequirement(name = BEARER))
  public CompanyHistory history(
      Principal principal,
      @RequestParam(name = "jobPostingId", required = false) String jobPostingId,
      @RequestParam(name = "candidateProfileId", required = false) String candidateProfileId,
      @RequestParam(name = "savedId", required = false) String savedId,
      @RequestParam(name = "applicationId", required = false) String applicationId) {
    AccountId recruiter = caller(principal);
    if (savedId != null) {
      return companyHistory.ofSaved(recruiter, id(savedId));
    }
    if (applicationId != null) {
      return companyHistory.ofApplicant(recruiter, id(applicationId));
    }
    return companyHistory.ofSuggested(recruiter, id(jobPostingId), id(candidateProfileId));
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }

  private static UUID id(String raw) {
    return IdentifierRules.uuidOrNotFound(raw);
  }
}
