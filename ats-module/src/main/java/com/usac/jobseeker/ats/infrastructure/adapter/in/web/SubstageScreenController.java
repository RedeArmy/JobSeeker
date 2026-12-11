package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesCommand;
import com.usac.jobseeker.ats.application.usecase.managesubstages.ManageSubstagesUseCase;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Pantalla de los estados internos de una vacante (REQ-R-01, BR-TRACK-06): crear y quitar desde el
 * tablero. Renombrar y ordenar quedan en la API. Un formulario normal con redirección: el tablero
 * se vuelve a leer completo. Un error viaja como un **código fijo** en la URL y la pantalla lo
 * traduce a su propio texto: nunca se refleja lo que llegó del formulario.
 */
@Controller
public class SubstageScreenController {

  private static final String BOARD = "redirect:/app/jobs/";
  private static final String BOARD_END = "/pipeline";

  private final ManageSubstagesUseCase manage;

  public SubstageScreenController(ManageSubstagesUseCase manage) {
    this.manage = manage;
  }

  @PostMapping("/app/jobs/{id}/substages")
  String add(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "stage", required = false) String stage,
      @RequestParam(name = "name", required = false) String name) {
    UUID job = uuid(id);
    String error = "";
    try {
      manage.execute(new ManageSubstagesCommand.Add(caller(principal), job, stage(stage), name));
    } catch (ValidationFailedException _) {
      error = "?substageError=invalid";
    } catch (AlreadyExistsException _) {
      error = "?substageError=duplicate";
    }
    return BOARD + job + BOARD_END + error;
  }

  @PostMapping("/app/jobs/{id}/substages/{substageId}/delete")
  String remove(
      Principal principal,
      @PathVariable("id") String id,
      @PathVariable("substageId") String substageId) {
    UUID job = uuid(id);
    manage.execute(new ManageSubstagesCommand.Remove(caller(principal), job, uuid(substageId)));
    return BOARD + job + BOARD_END;
  }

  private static PipelineStage stage(String raw) {
    try {
      return PipelineStage.valueOf(raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new ValidationFailedException(
          java.util.List.of(
              new com.usac.jobseeker.common.domain.error.FieldViolation("stage", "INVALID_VALUE")));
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
