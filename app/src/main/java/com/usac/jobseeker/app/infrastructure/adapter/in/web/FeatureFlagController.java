package com.usac.jobseeker.app.infrastructure.adapter.in.web;

import com.usac.jobseeker.app.infrastructure.features.FeatureFlagAdministration;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las banderas para un operador (ADR-0033). Para los demás no existen: `404`. */
@RestController
@Tag(name = "app", description = "Operación de la plataforma.")
class FeatureFlagController {

  private static final String BEARER = "bearer";
  private static final String BASE = "/api/v1/admin/feature-flags";

  private final FeatureFlagAdministration administration;

  FeatureFlagController(FeatureFlagAdministration administration) {
    this.administration = administration;
  }

  /** Una bandera. */
  @Schema(name = "FeatureFlag", description = "Una bandera de funcionalidad y su piloto.")
  record FlagResponse(
      @Schema(description = "Nombre estable de la bandera.") String name,
      @Schema(description = "`OFF`, `PILOT` u `ON`.") String state,
      @Schema(description = "Qué enciende.") String description,
      @Schema(description = "Cuentas del piloto (solo cuentan con `PILOT`).")
          List<UUID> pilotAccounts,
      @Schema(description = "Último cambio de estado.") Instant updatedAt) {}

  /** El estado nuevo. */
  @Schema(name = "SetFeatureFlagState", description = "El estado nuevo de una bandera.")
  record StateRequest(@Schema(description = "`OFF`, `PILOT` u `ON`.") String state) {}

  @GetMapping(BASE)
  @Operation(summary = "Banderas de funcionalidad", security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "Todas las banderas, por nombre.")
  @FeatureFlagResponses
  List<FlagResponse> list(Principal principal) {
    return administration.list(caller(principal)).stream()
        .map(
            f ->
                new FlagResponse(
                    f.name(),
                    f.state().name(),
                    f.description(),
                    f.pilotAccounts().stream().sorted().toList(),
                    f.updatedAt()))
        .toList();
  }

  @PutMapping(BASE + "/{name}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Cambiar el estado de una bandera",
      description = "Se audita; repetir el mismo estado no cambia nada.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "La bandera quedó en ese estado.")
  @ApiResponse(
      responseCode = "400",
      description = "`VALIDATION_FAILED`: el estado no existe.",
      content = @Content(schema = @Schema(ref = FeatureFlagResponses.ENVELOPE)))
  @FeatureFlagResponses
  void changeState(
      Principal principal, @PathVariable String name, @RequestBody StateRequest request) {
    administration.changeState(caller(principal), name, request.state());
  }

  @PutMapping(BASE + "/{name}/accounts/{accountId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Añadir una cuenta al piloto de una bandera",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "La cuenta está en el piloto.")
  @FeatureFlagResponses
  void addPilot(Principal principal, @PathVariable String name, @PathVariable UUID accountId) {
    administration.addPilotAccount(caller(principal), name, accountId);
  }

  @DeleteMapping(BASE + "/{name}/accounts/{accountId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Quitar una cuenta del piloto de una bandera",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "La cuenta ya no está en el piloto.")
  @FeatureFlagResponses
  void removePilot(Principal principal, @PathVariable String name, @PathVariable UUID accountId) {
    administration.removePilotAccount(caller(principal), name, accountId);
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
