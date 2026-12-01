package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsUseCase;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/** La búsqueda de vacantes del candidato (ADR-0023). Delgado: quién busca sale del token. */
@RestController
@Tag(name = "job")
public class JobSearchController {

  private final SearchJobPostingsUseCase finder;

  public JobSearchController(SearchJobPostingsUseCase finder) {
    this.finder = finder;
  }

  /** Los parámetros de la consulta; todos opcionales. */
  record Params(
      @Parameter(description = "Texto libre en español; admite comillas, `OR` y `-`.") String q,
      WorkModality modality,
      @Parameter(description = "Código de país, p. ej. `GT`.") String country,
      @Parameter(description = "Salario mínimo; exige moneda y periodo (BR-MATCH-10).")
          BigDecimal salaryMin,
      String salaryCurrency,
      SalaryPeriod salaryPeriod,
      @Parameter(description = "Deja fuera las cerradas.") Boolean onlyOpen,
      Integer page,
      Integer size) {}

  @GetMapping("/api/v1/job/postings/search")
  @Operation(
      summary = "Buscar vacantes",
      description =
          "Entre las publicadas y cerradas de otros reclutadores (BR-JOB-11); exige la capacidad de"
              + " candidato. Combina el texto en español, la tolerancia a errores de tipeo y, si el"
              + " modelo responde a tiempo, la cercanía de significado. Las cerradas van al final.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Una página de resultados.")
  @ApiResponse(
      responseCode = "400",
      description = "Un parámetro no válido (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no es candidata (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de búsquedas; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  public JobSearchResponse search(Principal principal, @ModelAttribute Params params) {
    return JobSearchResponse.from(
        finder.execute(
            new SearchJobPostingsQuery(
                caller(principal),
                params.q(),
                params.modality(),
                params.country(),
                params.salaryMin(),
                params.salaryCurrency(),
                params.salaryPeriod(),
                Boolean.TRUE.equals(params.onlyOpen()),
                params.page() == null ? 0 : params.page(),
                params.size() == null ? 20 : params.size())));
  }
}
