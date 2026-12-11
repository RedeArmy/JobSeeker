package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.listsavedjobsearches.ListSavedJobSearchesUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesCommand;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesUseCase;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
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
 * Las búsquedas de vacantes guardadas con alerta (REQ-C-02). Delgado y sin lógica. Detrás de la
 * bandera `saved-search-alerts`: apagada, estas rutas responden `404`.
 */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class SavedJobSearchController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String PATH = "/api/v1/job/saved-searches";

  private final ManageSavedJobSearchesUseCase manage;
  private final ListSavedJobSearchesUseCase list;

  public SavedJobSearchController(
      ManageSavedJobSearchesUseCase manage, ListSavedJobSearchesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  @Schema(name = "SavedJobSearchRequest")
  public record Request(
      @Schema(description = "Opcional, hasta 200 caracteres.") String text,
      @Schema(allowableValues = {"REMOTE", "HYBRID", "ONSITE"}) String modality,
      @Schema(description = "Código ISO de dos letras.", example = "GT") String country,
      @Schema(allowableValues = {"DAILY", "WEEKLY"}) String frequency) {}

  @Schema(name = "SavedJobSearch")
  public record Item(
      UUID id,
      String text,
      String modality,
      String country,
      String frequency,
      Instant createdAt,
      Instant lastCheckedAt) {
    static Item of(SavedJobSearch s) {
      return new Item(
          s.id(),
          s.text(),
          s.modality() == null ? null : s.modality().name(),
          s.country(),
          s.frequency().name(),
          s.createdAt(),
          s.lastCheckedAt());
    }
  }

  @GetMapping(PATH)
  @Operation(summary = "Mis búsquedas guardadas", security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(
      responseCode = "200",
      description = "Las búsquedas, de la más reciente a la más antigua.")
  @Errors
  public List<Item> searches(Principal principal) {
    return items(list.execute(caller(principal)));
  }

  @PostMapping(PATH)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Guardar una búsqueda para recibir un aviso",
      description =
          "Al menos el texto, la modalidad o el país. Hasta 10 por cuenta. Cuando haya vacantes"
              + " nuevas publicadas después de la última revisión, llega **un** aviso por el"
              + " periodo (`DAILY` o `WEEKLY`); sin novedades no se avisa.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "Las búsquedas, con la nueva.")
  @Errors
  public List<Item> save(Principal principal, @RequestBody Request body) {
    return items(
        manage.execute(
            new ManageSavedJobSearchesCommand.Add(
                caller(principal),
                body.text(),
                option("modality", body.modality(), WorkModality.class),
                body.country(),
                option("frequency", body.frequency(), SearchAlertFrequency.class))));
  }

  @DeleteMapping(PATH + "/{id}")
  @Operation(
      summary = "Quitar una búsqueda propia",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Las búsquedas que quedan.")
  @Errors
  public List<Item> remove(Principal principal, @PathVariable String id) {
    return items(
        manage.execute(new ManageSavedJobSearchesCommand.Remove(caller(principal), uuid(id))));
  }

  private static List<Item> items(List<SavedJobSearch> searches) {
    return searches.stream().map(Item::of).toList();
  }

  private static <E extends Enum<E>> E option(String field, String raw, Class<E> type) {
    if (raw == null || raw.isBlank()) {
      return null;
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

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description =
          "Un valor no es válido, falta algo que buscar o ya hay 10 (`VALIDATION_FAILED`).",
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
      responseCode = "404",
      description = "La función está apagada o la búsqueda no es tuya.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @interface Errors {}
}
