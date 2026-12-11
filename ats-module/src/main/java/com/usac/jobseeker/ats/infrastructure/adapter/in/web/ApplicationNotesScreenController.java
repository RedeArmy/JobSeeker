package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesQuery;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesCommand;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesUseCase;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La sección de notas internas del detalle de una postulación (REQ-R-02). Va en su propio
 * controlador para que sus errores no se expliquen con los textos del pipeline; la página la carga
 * con `hx-get`. El candidato no tiene ruta hacia aquí.
 */
@Controller
public class ApplicationNotesScreenController {

  private static final String BASE = "/app/pipeline/applications/{id}/notes";
  private static final String SECTION = "ats/notes :: section";

  private final ManageApplicationNotesUseCase manage;
  private final ListApplicationNotesUseCase list;

  public ApplicationNotesScreenController(
      ManageApplicationNotesUseCase manage, ListApplicationNotesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  /** Una nota como se muestra. */
  public record Shown(UUID id, String body, String on, boolean mine, boolean erased) {}

  @GetMapping(BASE)
  String notes(Principal principal, @PathVariable("id") String id, Model model) {
    fill(model, caller(principal), uuid(id), null);
    return SECTION;
  }

  @PostMapping(BASE)
  String add(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "body", required = false) String body,
      Model model) {
    return change(
        model,
        caller(principal),
        uuid(id),
        who -> new ManageApplicationNotesCommand.Add(who, uuid(id), body),
        "Nota añadida.");
  }

  @PutMapping(BASE + "/{noteId}")
  String edit(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("noteId") String noteId,
      @RequestParam(name = "body", required = false) String body,
      Model model) {
    return change(
        model,
        caller(principal),
        uuid(id),
        who -> new ManageApplicationNotesCommand.Edit(who, uuid(id), uuid(noteId), body),
        "Nota guardada.");
  }

  @DeleteMapping(BASE + "/{noteId}")
  String remove(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("noteId") String noteId,
      Model model) {
    return change(
        model,
        caller(principal),
        uuid(id),
        who -> new ManageApplicationNotesCommand.Remove(who, uuid(id), uuid(noteId)),
        "Nota quitada.");
  }

  // Un texto inválido vuelve a la misma sección con su aviso, no a una página de error.
  private String change(
      Model model,
      AccountId recruiter,
      UUID application,
      java.util.function.Function<AccountId, ManageApplicationNotesCommand> command,
      String done) {
    try {
      manage.execute(command.apply(recruiter));
      fill(model, recruiter, application, done);
    } catch (ValidationFailedException _) {
      fill(model, recruiter, application, null);
      model.addAttribute("error", "La nota debe tener de 1 a 2 000 caracteres.");
    }
    return SECTION;
  }

  private void fill(Model model, AccountId recruiter, UUID application, String notice) {
    List<ApplicationNote> all = list.execute(new ListApplicationNotesQuery(recruiter, application));
    model.addAttribute("applicationId", application);
    model.addAttribute(
        "notes",
        all.stream()
            .map(
                n ->
                    new Shown(
                        n.id(),
                        n.erased() ? "" : n.body(),
                        PipelineLabels.day(n.updatedAt()),
                        n.isBy(recruiter),
                        n.erased()))
            .toList());
    model.addAttribute("notice", notice);
  }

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
