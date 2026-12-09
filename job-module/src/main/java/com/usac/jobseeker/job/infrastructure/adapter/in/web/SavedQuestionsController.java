package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.ManageSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.RemoveSavedQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.SaveQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managesavedquestions.UpdateSavedQuestionCommand;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las preguntas guardadas en la API (BR-APPQ-12): la bolsa de la empresa activa o, sin ella, la
 * personal. Una pregunta de otra bolsa no existe para quien la pide (`404`).
 */
@RestController
@Tag(name = "job")
public class SavedQuestionsController {

  private static final String BASE = "/api/v1/job/saved-questions";
  private static final String ONE = BASE + "/{id}";

  private final ListSavedQuestionsUseCase list;
  private final ManageSavedQuestionsUseCase manage;

  public SavedQuestionsController(
      ListSavedQuestionsUseCase list, ManageSavedQuestionsUseCase manage) {
    this.list = list;
    this.manage = manage;
  }

  @GetMapping(BASE)
  @Operation(
      summary = "Las preguntas guardadas",
      description =
          "Las de la empresa activa del reclutador o, sin empresa, las de su bolsa personal."
              + " Al entrar en una empresa, las personales pasan a ella.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "La bolsa.")
  @JobWriteResponses
  public SavedQuestionsContract.Bank savedQuestions(Principal principal) {
    return SavedQuestionsContract.Bank.from(list.execute(caller(principal)));
  }

  @PostMapping(BASE)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Guardar una pregunta en la bolsa",
      description =
          "Con las mismas reglas que una pregunta de vacante. Una bolsa llena responde"
              + " `400 TOO_MANY`. Mientras la función esté en piloto, solo para las cuentas que lo"
              + " tienen (`404` para las demás).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "201", description = "Guardada.")
  @JobWriteResponses
  public SavedQuestionsContract.Saved saveQuestion(
      Principal principal, @RequestBody SavedQuestionsContract.Write body) {
    return SavedQuestionsContract.Saved.from(
        manage.save(new SaveQuestionCommand(caller(principal), draft(body))));
  }

  @PutMapping(ONE)
  @Operation(
      summary = "Corregir una pregunta guardada",
      description = "Las vacantes que ya la copiaron no cambian (BR-APPQ-11).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Corregida.")
  @JobWriteResponses
  public SavedQuestionsContract.Saved updateSavedQuestion(
      Principal principal,
      @PathVariable String id,
      @RequestBody SavedQuestionsContract.Write body) {
    return SavedQuestionsContract.Saved.from(
        manage.update(
            new UpdateSavedQuestionCommand(
                caller(principal), questionId(id), version(body.version()), draft(body))));
  }

  @DeleteMapping(ONE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Quitar una pregunta guardada",
      description = "Las vacantes que ya la copiaron la conservan.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "204", description = "Quitada.")
  @JobWriteResponses
  public void removeSavedQuestion(
      Principal principal,
      @PathVariable String id,
      @RequestParam(name = "version", required = false) Long expected) {
    manage.remove(
        new RemoveSavedQuestionCommand(caller(principal), questionId(id), version(expected)));
  }

  private static ApplicationQuestionDraft draft(SavedQuestionsContract.Write body) {
    return body == null || body.question() == null ? null : body.question().draft();
  }

  // Un identificador que no es un UUID no puede existir: se trata como inexistente.
  private static UUID questionId(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
