package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesQuery;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesUseCase;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesCommand;
import com.usac.jobseeker.ats.application.usecase.managestagemessages.ManageStageMessagesUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La sección de mensajes por columna del tablero (REQ-R-06). Va en su propio controlador y se carga
 * con `hx-get`, igual que las notas. El mensaje lo ve el candidato dentro de su postulación.
 */
@Controller
public class StageMessageScreenController {

  private static final String BASE = "/app/jobs/{id}/stage-messages";
  private static final String SECTION = "ats/stage-messages :: section";

  private final ManageStageMessagesUseCase manage;
  private final ListStageMessagesUseCase list;

  public StageMessageScreenController(
      ManageStageMessagesUseCase manage, ListStageMessagesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  /** Una columna con su mensaje actual. */
  public record Row(String code, String title, String body) {}

  @GetMapping(BASE)
  String messages(Principal principal, @PathVariable("id") String id, Model model) {
    fill(model, caller(principal), uuid(id), null);
    return SECTION;
  }

  @PostMapping(BASE + "/{stage}")
  String save(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("stage") String stage,
      @RequestParam(name = "body", required = false) String body,
      Model model) {
    AccountId recruiter = caller(principal);
    UUID job = uuid(id);
    PipelineStage column = stage(stage);
    try {
      // Un texto vacío quita el mensaje: es la forma natural de hacerlo desde un formulario.
      if (body == null || body.isBlank()) {
        manage.execute(new ManageStageMessagesCommand.Clear(recruiter, job, column));
      } else {
        manage.execute(new ManageStageMessagesCommand.Set(recruiter, job, column, body));
      }
      fill(model, recruiter, job, "Guardado.");
    } catch (ValidationFailedException _) {
      fill(model, recruiter, job, null);
      model.addAttribute("error", "El mensaje debe tener como máximo 500 caracteres.");
    }
    return SECTION;
  }

  private void fill(Model model, AccountId recruiter, UUID job, String notice) {
    Map<PipelineStage, String> current = list.execute(new ListStageMessagesQuery(recruiter, job));
    model.addAttribute("jobId", job);
    model.addAttribute(
        "rows",
        PipelineLabels.COLUMNS.stream()
            .map(
                code ->
                    new Row(
                        code,
                        PipelineLabels.stage(code),
                        current.getOrDefault(PipelineStage.valueOf(code), "")))
            .toList());
    model.addAttribute("notice", notice);
  }

  private static PipelineStage stage(String raw) {
    try {
      return PipelineStage.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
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
