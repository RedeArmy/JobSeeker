package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageCommand;
import com.usac.jobseeker.ats.application.usecase.changeapplicationstage.ChangeApplicationStageUseCase;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.decideapplication.DecideApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationQuery;
import com.usac.jobseeker.ats.application.usecase.getapplication.GetApplicationUseCase;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvQuery;
import com.usac.jobseeker.ats.application.usecase.getapplicationcv.GetApplicationCvUseCase;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsQuery;
import com.usac.jobseeker.ats.application.usecase.listjobapplications.ListJobApplicationsUseCase;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.reopenapplication.ReopenApplicationUseCase;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * El pipeline del reclutador (tdd/ats-tracker-modules.md §8). Delgado y sin lógica. Lo ajeno no
 * existe: una vacante o postulación de otro reclutador es `404`, no `403` (BR-VIS-03).
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class PipelineController {

  private static final String ERROR_ENVELOPE = AtsApiDocs.ERROR_ENVELOPE;
  private static final String BEARER = "bearer";
  private static final String APPLICATION = "/api/v1/ats/applications/{id}";

  private final ListJobApplicationsUseCase list;
  private final GetApplicationUseCase get;
  private final Moves moves;

  /** Los casos de uso que mueven una postulación, agrupados para que el constructor sea legible. */
  public record Moves(
      ChangeApplicationStageUseCase stage,
      DecideApplicationUseCase decide,
      ReopenApplicationUseCase reopen,
      GetApplicationCvUseCase cv) {}

  /** El que usa Spring: un caso de uso por parámetro, como el resto de controladores. */
  @Autowired
  public PipelineController(
      ListJobApplicationsUseCase list,
      GetApplicationUseCase get,
      ChangeApplicationStageUseCase stage,
      DecideApplicationUseCase decide,
      ReopenApplicationUseCase reopen,
      GetApplicationCvUseCase cv) {
    this(list, get, new Moves(stage, decide, reopen, cv));
  }

  PipelineController(ListJobApplicationsUseCase list, GetApplicationUseCase get, Moves moves) {
    this.list = list;
    this.get = get;
    this.moves = moves;
  }

  @GetMapping("/api/v1/ats/jobs/{id}/applications")
  @Operation(
      summary = "El pipeline de una vacante propia",
      description =
          "Las postulaciones con su puntaje, por puntaje (mayor primero; los pendientes al final) o"
              + " por fecha, filtrables por estado, columna y puntaje mínimo, y paginadas. El"
              + " puntaje es preliminar mientras `calibrated` sea falso (ADR-0030).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Una página del pipeline.")
  @ApiResponse(
      responseCode = "400",
      description = "Un filtro, el orden o la paginación no son válidos (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de reclutador (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "La vacante no existe, está eliminada o es de otro reclutador.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public PipelineResponses.Page listJobApplications(
      Principal principal,
      @PathVariable String id,
      @Parameter(description = "`ACTIVE`, `HIRED`, `REJECTED` o `WITHDRAWN`.")
          @RequestParam(required = false)
          String status,
      @Parameter(description = "`NEW`, `REVIEW`, `INTERVIEW` u `OFFER`.")
          @RequestParam(required = false)
          String stage,
      @Parameter(description = "De 0 a 100; deja fuera a los de puntaje pendiente.")
          @RequestParam(required = false)
          Double minScore,
      @Parameter(description = "`SCORE` (por defecto) o `DATE`.")
          @RequestParam(defaultValue = "SCORE")
          String sort,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return PipelineResponses.Page.from(
        list.execute(
            new ListJobApplicationsQuery(
                caller(principal),
                uuidOrNotFound(id),
                option("status", status, ApplicationStatus.class),
                option("stage", stage, PipelineStage.class),
                minScore,
                required("sort", sort, ListJobApplicationsQuery.Sort.class),
                page,
                size)));
  }

  @GetMapping(APPLICATION)
  @Operation(
      summary = "El detalle de una postulación",
      description =
          "Para el dueño de la vacante: el candidato con su contacto (REQ-C-07), el puntaje con su"
              + " desglose y el de postular, y el historial con los motivos de descarte.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "La postulación.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de reclutador (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No existe, o su vacante es de otro reclutador o está eliminada.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public PipelineResponses.Detail getApplication(Principal principal, @PathVariable String id) {
    return PipelineResponses.Detail.from(
        get.execute(new GetApplicationQuery(caller(principal), uuidOrNotFound(id))));
  }

  @PutMapping(APPLICATION + "/stage")
  @Operation(
      summary = "Mover una postulación de columna",
      description =
          "Hacia delante o hacia atrás, solo si está en proceso. Guarda la foto del puntaje de esta"
              + " etapa (TD-040). Devuelve el detalle con la versión nueva.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "La postulación movida.")
  @MoveResponses
  public PipelineResponses.Detail changeStage(
      Principal principal, @PathVariable String id, @RequestBody PipelineRequests.Stage body) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    moves
        .stage()
        .execute(
            new ChangeApplicationStageCommand(
                recruiter,
                application,
                required("stage", body.stage(), PipelineStage.class),
                version(body.version()),
                body.substageId()));
    return detail(recruiter, application);
  }

  @PostMapping(APPLICATION + "/decision")
  @Operation(
      summary = "Contratar o descartar",
      description =
          "Solo una postulación en proceso. Descartar exige un motivo del catálogo (D5), que el"
              + " candidato nunca ve: él ve «No continúa» (BR-TRACK-03).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "La postulación decidida.")
  @MoveResponses
  public PipelineResponses.Detail decide(
      Principal principal, @PathVariable String id, @RequestBody PipelineRequests.Decision body) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    moves
        .decide()
        .execute(
            new DecideApplicationCommand(
                recruiter,
                application,
                required("decision", body.decision(), DecideApplicationCommand.Decision.class),
                option("reason", body.reason(), RejectionReason.class),
                version(body.version())));
    return detail(recruiter, application);
  }

  @PostMapping(APPLICATION + "/reopening")
  @Operation(
      summary = "Reabrir un descarte",
      description =
          "Vuelve a estar en proceso en la columna que tenía, con su historial (D3, BR-TRACK-04)."
              + " No si la vacante está archivada.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "La postulación reabierta.")
  @MoveResponses
  public PipelineResponses.Detail reopen(
      Principal principal, @PathVariable String id, @RequestBody PipelineRequests.Reopen body) {
    AccountId recruiter = caller(principal);
    UUID application = uuidOrNotFound(id);
    moves
        .reopen()
        .execute(new ReopenApplicationCommand(recruiter, application, version(body.version())));
    return detail(recruiter, application);
  }

  @GetMapping(APPLICATION + "/cv")
  @Operation(
      summary = "Descargar el CV con que se postuló",
      description =
          "Redirige a una URL firmada de vida corta (ADR-0021 §3): la versión que el candidato"
              + " envió, no la vigente.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "302", description = "Redirección a la URL firmada.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de reclutador (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No existe, o su vacante es de otro reclutador o está eliminada.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "410",
      description = "El candidato eliminó su cuenta: su CV ya no existe (`RESOURCE_GONE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ResponseEntity<Void> downloadCv(Principal principal, @PathVariable String id) {
    URI url = moves.cv().execute(new GetApplicationCvQuery(caller(principal), uuidOrNotFound(id)));
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(url)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  private PipelineResponses.Detail detail(AccountId recruiter, UUID application) {
    return PipelineResponses.Detail.from(
        get.execute(new GetApplicationQuery(recruiter, application)));
  }

  // La versión es obligatoria en toda escritura: sin ella no hay forma de saber qué se leyó.
  private static long version(Long value) {
    if (value == null) {
      throw new ValidationFailedException(List.of(new FieldViolation("version", "REQUIRED")));
    }
    return value;
  }

  private static <E extends Enum<E>> E option(String field, String raw, Class<E> type) {
    return raw == null || raw.isBlank() ? null : required(field, raw, type);
  }

  // Un valor fuera del catálogo es un error del cliente con su campo, no un 500.
  private static <E extends Enum<E>> E required(String field, String raw, Class<E> type) {
    if (raw == null || raw.isBlank()) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "REQUIRED")));
    }
    try {
      return Enum.valueOf(type, raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "INVALID_VALUE")));
    }
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena (`SubjectValidator`).
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
