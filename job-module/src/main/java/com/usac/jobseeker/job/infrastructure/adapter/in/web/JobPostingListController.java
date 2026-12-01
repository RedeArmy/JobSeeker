package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.scope;

import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * El listado de vacantes (`listjobpostings`, TDD de job §10.3), aparte del controlador de la
 * vacante: es una lectura de colección con sus propias reglas de capacidad, y así cada controlador
 * recibe solo los casos de uso que usa. Comparte la etiqueta `job` de la especificación (ADR-0010).
 */
@RestController
@Tag(name = "job")
public class JobPostingListController {

  private final ListJobPostingsUseCase list;

  public JobPostingListController(ListJobPostingsUseCase list) {
    this.list = list;
  }

  @GetMapping("/api/v1/job/postings")
  @Operation(
      summary = "Listar vacantes",
      description =
          "`scope=OPEN` (por defecto) es el listado general del candidato: solo las publicadas y"
              + " las cerradas de otros reclutadores, las publicadas primero (BR-JOB-11); exige la"
              + " capacidad de candidato. `scope=MINE` son las propias en cualquier estado salvo"
              + " eliminada, de la más nueva a la más vieja; exige la de reclutador. Para buscar por"
              + " texto está `/api/v1/job/postings/search`.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Una página de vacantes resumidas.")
  @ApiResponse(
      responseCode = "400",
      description = "`page` negativa o `size` fuera de 1 a 50 (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no tiene la capacidad que pide el listado (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  public JobPostingPageResponse listPostings(
      Principal principal,
      @Parameter(description = "`OPEN` (por defecto) o `MINE`.")
          @RequestParam(defaultValue = "OPEN")
          String scope,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return JobPostingPageResponse.from(
        list.execute(new ListJobPostingsQuery(caller(principal), scope(scope), page, size)));
  }
}
