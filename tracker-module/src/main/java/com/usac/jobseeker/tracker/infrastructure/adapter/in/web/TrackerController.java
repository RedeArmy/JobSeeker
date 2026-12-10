package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static com.usac.jobseeker.tracker.infrastructure.adapter.in.web.ScreenRequests.caller;
import static com.usac.jobseeker.tracker.infrastructure.adapter.in.web.ScreenRequests.uuidOrNotFound;

import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationQuery;
import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationUseCase;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsQuery;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * El tracker del candidato (tdd/ats-tracker-modules.md §4.2 y §8). Solo lectura: retirar una
 * postulación es de `ats`. El candidato sale del token, nunca de la ruta.
 */
@RestController
@Tag(name = "tracker", description = "Seguimiento de postulaciones del candidato (módulo tracker).")
public class TrackerController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String PATH = "/api/v1/tracker/applications";

  private final ListMyApplicationsUseCase list;
  private final GetMyApplicationUseCase get;

  public TrackerController(ListMyApplicationsUseCase list, GetMyApplicationUseCase get) {
    this.list = list;
    this.get = get;
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Mis postulaciones",
      description =
          "De la más reciente a la más antigua, con la vacante (también si se cerró o se eliminó),"
              + " el estado, la columna pública y el historial. Nunca el motivo de un descarte."
              + " Paginada: `page` desde 0 y `size` de 1 a 100.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(
      responseCode = "200",
      description = "Una página de las postulaciones del candidato.",
      content = @Content(schema = @Schema(implementation = MyApplicationPageResponse.class)))
  @ApiResponse(
      responseCode = "400",
      description = "`page` o `size` fuera de rango (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de candidato (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public MyApplicationPageResponse listMyApplications(
      Principal principal,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "" + ListMyApplicationsQuery.DEFAULT_SIZE) int size) {
    return MyApplicationPageResponse.from(
        list.execute(new ListMyApplicationsQuery(caller(principal), page, size)));
  }

  @GetMapping(PATH + "/{id}")
  @Operation(
      summary = "Una postulación propia",
      description = "El detalle con su historial completo (BR-TRACK-02).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "La postulación.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de candidato (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No existe o es de otro candidato: no se distingue.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public MyApplicationResponse getMyApplication(Principal principal, @PathVariable String id) {
    return MyApplicationResponse.from(
        get.execute(new GetMyApplicationQuery(caller(principal), uuidOrNotFound(id))));
  }
}
