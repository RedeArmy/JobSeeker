package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesQuery;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesCommand;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesUseCase;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las notas internas del reclutador sobre una postulación (REQ-R-02). Delgado y sin lógica. Una
 * postulación ajena es `404`, no `403` (BR-VIS-03). El candidato no tiene ninguna ruta hacia aquí.
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class ApplicationNotesController {

  private static final String BEARER = "bearer";
  private static final String NOTES_PATH = "/api/v1/ats/applications/{id}/notes";

  private final ManageApplicationNotesUseCase manage;
  private final ListApplicationNotesUseCase list;

  public ApplicationNotesController(
      ManageApplicationNotesUseCase manage, ListApplicationNotesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  @Schema(name = "NoteRequest")
  public record Body(
      @Schema(description = "De 1 a 2 000 caracteres, varias líneas.", example = "Pidió remoto")
          String body) {}

  @Schema(name = "ApplicationNote")
  public record Item(
      UUID id,
      String body,
      @Schema(description = "Si la escribió quien consulta; solo esa se puede editar o quitar.")
          boolean mine,
      Instant createdAt,
      Instant updatedAt,
      @Schema(description = "Verdadero si se vació al anonimizar al candidato (BR-DATA-05).")
          boolean erased) {
    static Item of(ApplicationNote n, AccountId viewer) {
      return new Item(n.id(), n.body(), n.isBy(viewer), n.createdAt(), n.updatedAt(), n.erased());
    }
  }

  @GetMapping(NOTES_PATH)
  @Operation(
      summary = "Las notas internas de una postulación",
      description =
          "De la más antigua a la más reciente. Solo para quien gestiona la vacante: el candidato"
              + " nunca las ve y no entran en la exportación de sus datos. Leerlas queda"
              + " auditado, sin el texto.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Las notas.")
  @MoveResponses
  public List<Item> notes(Principal principal, @PathVariable String id) {
    AccountId viewer = caller(principal);
    return list.execute(new ListApplicationNotesQuery(viewer, uuid(id))).stream()
        .map(n -> Item.of(n, viewer))
        .toList();
  }

  @PostMapping(NOTES_PATH)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Añadir una nota interna", security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "201", description = "Las notas, con la nueva.")
  @MoveResponses
  public List<Item> add(Principal principal, @PathVariable String id, @RequestBody Body body) {
    AccountId who = caller(principal);
    return items(
        manage.execute(new ManageApplicationNotesCommand.Add(who, uuid(id), body.body())), who);
  }

  @PutMapping(NOTES_PATH + "/{noteId}")
  @Operation(
      summary = "Editar una nota propia",
      description = "Una nota de otro reclutador, o ya vaciada, responde `404`.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Las notas.")
  @MoveResponses
  public List<Item> edit(
      Principal principal,
      @PathVariable String id,
      @PathVariable String noteId,
      @RequestBody Body body) {
    AccountId who = caller(principal);
    return items(
        manage.execute(
            new ManageApplicationNotesCommand.Edit(who, uuid(id), uuid(noteId), body.body())),
        who);
  }

  @DeleteMapping(NOTES_PATH + "/{noteId}")
  @Operation(summary = "Quitar una nota propia", security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Las notas que quedan.")
  @MoveResponses
  public List<Item> remove(
      Principal principal, @PathVariable String id, @PathVariable String noteId) {
    AccountId who = caller(principal);
    return items(
        manage.execute(new ManageApplicationNotesCommand.Remove(who, uuid(id), uuid(noteId))), who);
  }

  private static List<Item> items(List<ApplicationNote> notes, AccountId viewer) {
    return notes.stream().map(n -> Item.of(n, viewer)).toList();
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
