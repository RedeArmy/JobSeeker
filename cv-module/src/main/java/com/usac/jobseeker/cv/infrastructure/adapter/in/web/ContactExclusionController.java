package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusion;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.ManageCompanyExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las listas de exclusión del descubrimiento (ADR-0035 §4): la cuenta sale del token. */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class ContactExclusionController {

  private static final String COMPANIES_PATH = "/api/v1/me/candidate-profile/company-exclusions";
  private static final String CANDIDATES_PATH = "/api/v1/me/candidate-exclusions";

  private final ManageCompanyExclusionsUseCase companies;
  private final ManageRecruiterExclusionsUseCase candidates;

  public ContactExclusionController(
      ManageCompanyExclusionsUseCase companies, ManageRecruiterExclusionsUseCase candidates) {
    this.companies = companies;
    this.candidates = candidates;
  }

  record CompanyRequest(String companyName) {}

  record CompanyList(List<CompanyExclusion> exclusions) {}

  record CandidateList(List<RecruiterExclusion> exclusions) {}

  @GetMapping(COMPANIES_PATH)
  @Operation(
      summary = "Consultar las empresas que excluí",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "La lista, por nombre.")
  @CandidateWriteResponses
  public CompanyList listCompanies(Principal principal) {
    return new CompanyList(companies.list(caller(principal)));
  }

  @PostMapping(COMPANIES_PATH)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Excluir una empresa",
      description =
          "Dejo de ver sus vacantes y de poder postular a ellas; la empresa no se entera. El nombre se"
              + " compara exacto con las empresas registradas, sin mayúsculas, acentos ni formas"
              + " legales, también con las que se registren después.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.CREATED, description = "Añadida; devuelve la lista completa.")
  @CandidateWriteResponses
  public CompanyList excludeCompany(Principal principal, @RequestBody CompanyRequest body) {
    return new CompanyList(companies.add(caller(principal), body.companyName()));
  }

  @DeleteMapping(COMPANIES_PATH + "/{id}")
  @Operation(
      summary = "Quitar una empresa de mi lista de exclusión",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Quitada; devuelve la lista completa.")
  @CandidateWriteResponses
  public CompanyList removeCompany(Principal principal, @PathVariable UUID id) {
    return new CompanyList(companies.remove(caller(principal), id));
  }

  @GetMapping(CANDIDATES_PATH)
  @Operation(
      summary = "Consultar los candidatos que excluí como reclutador",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(
      responseCode = ApiDocs.OK,
      description = "La lista, de la más reciente a la antigua.")
  @CandidateWriteResponses
  public CandidateList listCandidates(Principal principal) {
    return new CandidateList(candidates.list(caller(principal)));
  }

  @PutMapping(CANDIDATES_PATH + "/{candidateProfileId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Excluir a un candidato",
      description =
          "Es personal: un colega de mi empresa sigue viéndolo. El candidato deja de ver mis vacantes"
              + " y no se entera.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "204", description = "Excluido; repetirlo no cambia nada.")
  @CandidateWriteResponses
  public void excludeCandidate(Principal principal, @PathVariable UUID candidateProfileId) {
    candidates.add(caller(principal), candidateProfileId);
  }

  @DeleteMapping(CANDIDATES_PATH + "/{candidateProfileId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Quitar a un candidato de mi lista de exclusión",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "204", description = "Quitado.")
  @CandidateWriteResponses
  public void removeCandidate(Principal principal, @PathVariable UUID candidateProfileId) {
    candidates.remove(caller(principal), candidateProfileId);
  }
}
