package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.listscheduledjobpostingtransitions.ListScheduledJobPostingTransitionsUseCase;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionCommand;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionUseCase;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las transiciones programadas de una vacante propia (BR-JOB-12 a 20). Delgado y sin lógica. Detrás
 * de la bandera `scheduled-transitions`: apagada, estas rutas responden `404`.
 */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class ScheduledTransitionsController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String PATH = "/api/v1/job/postings/{id}/scheduled-transitions";

  private final ScheduleJobPostingTransitionUseCase schedule;
  private final CancelScheduledJobPostingTransitionUseCase cancel;
  private final ListScheduledJobPostingTransitionsUseCase list;

  public ScheduledTransitionsController(
      ScheduleJobPostingTransitionUseCase schedule,
      CancelScheduledJobPostingTransitionUseCase cancel,
      ListScheduledJobPostingTransitionsUseCase list) {
    this.schedule = schedule;
    this.cancel = cancel;
    this.list = list;
  }

  @Schema(name = "ScheduleTransitionRequest")
  public record Request(
      @Schema(allowableValues = {"DRAFT", "PUBLISHED", "CLOSED", "ARCHIVED"}) String from,
      @Schema(allowableValues = {"PUBLISHED", "CLOSED", "DELETED"}) String to,
      @Schema(
              description = "Un instante con su desfase, futuro y dentro del horizonte.",
              example = "2026-08-15T14:00:00Z")
          String scheduledAt) {}

  @Schema(name = "ScheduledTransition")
  public record Item(
      UUID id,
      String from,
      String to,
      Instant scheduledAt,
      @Schema(allowableValues = {"PENDING", "EXECUTED", "CANCELLED", "SKIPPED"}) String state,
      @Schema(description = "Solo si está omitida: por qué no se ejecutó.") String skipReason,
      Instant resolvedAt) {
    static Item of(ScheduledTransition s) {
      return new Item(
          s.id(),
          s.from().name(),
          s.to().name(),
          s.scheduledAt(),
          s.state().name(),
          s.skipReason() == null ? null : s.skipReason().name(),
          s.resolvedAt());
    }
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Las transiciones programadas de una vacante propia",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Las más recientes, de la más próxima atrás.")
  @Errors
  public List<Item> scheduled(Principal principal, @PathVariable String id) {
    return list.execute(caller(principal), postingId(id)).stream().map(Item::of).toList();
  }

  @PostMapping(PATH)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Programar un cambio de estado de la vacante",
      description =
          "Los pares programables son `DRAFT→PUBLISHED`, `PUBLISHED→CLOSED`, `CLOSED→PUBLISHED` y"
              + " `ARCHIVED→DELETED`. Programar de nuevo el mismo destino reemplaza la pendiente."
              + " Se puede encadenar por adelantado; el orden de las fechas se valida. Si al llegar"
              + " la fecha el estado ya no es `from`, se omite y no se fuerza.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "La programación creada.")
  @Errors
  public Item create(Principal principal, @PathVariable String id, @RequestBody Request body) {
    return Item.of(
        schedule.execute(
            new ScheduleJobPostingTransitionCommand(
                caller(principal),
                postingId(id),
                status("from", body.from()),
                status("to", body.to()),
                instant(body.scheduledAt()))));
  }

  @DeleteMapping(PATH + "/{scheduleId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Cancelar una transición programada pendiente",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "204", description = "Cancelada.")
  @Errors
  public void remove(
      Principal principal, @PathVariable String id, @PathVariable String scheduleId) {
    cancel.execute(
        new CancelScheduledJobPostingTransitionUseCase.Command(
            caller(principal), postingId(id), uuidOrNotFound(scheduleId)));
  }

  private static JobStatus status(String field, String value) {
    try {
      return JobStatus.valueOf(value == null ? "" : value);
    } catch (IllegalArgumentException unknown) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "INVALID")));
    }
  }

  private static Instant instant(String value) {
    try {
      return Instant.parse(value == null ? "" : value);
    } catch (DateTimeParseException unreadable) {
      throw new ValidationFailedException(List.of(new FieldViolation("scheduledAt", "INVALID")));
    }
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description =
          "Par, fecha u orden de la cadena no válidos (`VALIDATION_FAILED`: `INVALID_PAIR`,"
              + " `SCHEDULE_PAST`, `SCHEDULE_TOO_FAR`, `CHAIN_ORDER`).",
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
      description = "La función está apagada, la vacante no es tuya o la programación no existe.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @interface Errors {}
}
