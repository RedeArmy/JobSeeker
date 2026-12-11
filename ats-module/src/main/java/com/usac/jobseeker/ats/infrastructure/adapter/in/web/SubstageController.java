package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesQuery;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesUseCase;
import com.usac.jobseeker.ats.application.usecase.listsubstages.SubstageBoard;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesCommand;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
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

/**
 * Los estados internos que el reclutador define dentro de las cuatro columnas fijas (REQ-R-01,
 * BR-TRACK-03). Delgado y sin lógica. Una vacante ajena es `404`, no `403` (BR-VIS-03). El
 * candidato no tiene ninguna ruta hacia aquí.
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class SubstageController {

  private static final String BEARER = "bearer";
  private static final String JOB = "/api/v1/ats/jobs/{id}/substages";

  private final ManageSubstagesUseCase manage;
  private final ListSubstagesUseCase list;

  public SubstageController(ManageSubstagesUseCase manage, ListSubstagesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  @Schema(name = "SubstageItem")
  public record Item(UUID id, String stage, String name, int position) {
    static Item from(PipelineSubstage s) {
      return new Item(s.id(), s.stage().name(), s.name(), s.position());
    }
  }

  @Schema(name = "SubstageAssignment")
  public record Assignment(UUID applicationId, UUID substageId) {}

  @Schema(name = "SubstageBoard")
  public record Board(List<Item> substages, List<Assignment> assignments) {
    static Board from(SubstageBoard board) {
      return new Board(
          board.substages().stream().map(Item::from).toList(),
          board.assignments().entrySet().stream()
              .map(e -> new Assignment(e.getKey(), e.getValue()))
              .toList());
    }
  }

  @GetMapping(JOB)
  @Operation(
      summary = "Los estados internos de una vacante propia y la etiqueta de cada postulación",
      description =
          "Por columna y orden. Solo para el reclutador: el candidato ve la columna y nunca estas"
              + " etiquetas (BR-TRACK-03).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los estados y las etiquetas.")
  @MoveResponses
  public Board board(Principal principal, @PathVariable String id) {
    return Board.from(list.execute(new ListSubstagesQuery(caller(principal), uuid(id))));
  }

  @PostMapping(JOB)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Crear un estado interno dentro de una columna",
      description =
          "Hasta 8 por columna y 24 por vacante. Un nombre repetido en la columna, sin distinguir"
              + " mayúsculas, responde `409 ALREADY_EXISTS`.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "201", description = "Los estados de la vacante, con el nuevo.")
  @MoveResponses
  public List<Item> add(
      Principal principal, @PathVariable String id, @RequestBody PipelineRequests.Substage body) {
    return items(
        manage.execute(
            new ManageSubstagesCommand.Add(
                caller(principal), uuid(id), stage(body.stage()), body.name())));
  }

  @PutMapping(JOB + "/{substageId}")
  @Operation(
      summary = "Renombrar un estado interno",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los estados de la vacante.")
  @MoveResponses
  public List<Item> rename(
      Principal principal,
      @PathVariable String id,
      @PathVariable String substageId,
      @RequestBody PipelineRequests.Substage body) {
    return items(
        manage.execute(
            new ManageSubstagesCommand.Rename(
                caller(principal), uuid(id), uuid(substageId), body.name())));
  }

  @PutMapping("/api/v1/ats/jobs/{id}/substage-order")
  @Operation(
      summary = "Ordenar los estados internos de una columna",
      description = "Se envían **todos** los estados de la columna, en el orden deseado.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los estados de la vacante.")
  @MoveResponses
  public List<Item> reorder(
      Principal principal,
      @PathVariable String id,
      @RequestBody PipelineRequests.SubstageOrder body) {
    return items(
        manage.execute(
            new ManageSubstagesCommand.Reorder(
                caller(principal), uuid(id), stage(body.stage()), body.ids())));
  }

  @DeleteMapping(JOB + "/{substageId}")
  @Operation(
      summary = "Quitar un estado interno",
      description = "Sus postulaciones quedan en la columna, sin etiqueta.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Los estados que quedan.")
  @MoveResponses
  public List<Item> remove(
      Principal principal, @PathVariable String id, @PathVariable String substageId) {
    return items(
        manage.execute(
            new ManageSubstagesCommand.Remove(caller(principal), uuid(id), uuid(substageId))));
  }

  private static List<Item> items(List<PipelineSubstage> substages) {
    return substages.stream().map(Item::from).toList();
  }

  // Un valor fuera del catálogo es un error del cliente con su campo, no un 500.
  private static PipelineStage stage(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new ValidationFailedException(List.of(new FieldViolation("stage", "REQUIRED")));
    }
    try {
      return PipelineStage.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(List.of(new FieldViolation("stage", "INVALID_VALUE")));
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
}
