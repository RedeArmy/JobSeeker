package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.CreateStandardQuestionCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.ManageStandardQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionStatusCommand;
import com.usac.jobseeker.job.application.usecase.managestandardquestions.UpdateStandardQuestionCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * La bolsa estándar en la API (BR-APPQ-10): los reclutadores leen las activas y los operadores la
 * mantienen. Para quien no es operador, la parte de administración no existe (`404`).
 */
@RestController
@Tag(name = "job")
public class StandardQuestionsController {

  private static final String RECRUITER = "/api/v1/job/standard-questions";
  private static final String ADMIN = "/api/v1/admin/standard-questions";
  private static final String RETIREMENT = ADMIN + "/{id}/retirement";
  private static final String RESTORATION = ADMIN + "/{id}/restoration";

  private final ListStandardQuestionsUseCase list;
  private final ManageStandardQuestionsUseCase manage;

  public StandardQuestionsController(
      ListStandardQuestionsUseCase list, ManageStandardQuestionsUseCase manage) {
    this.list = list;
    this.manage = manage;
  }

  @GetMapping(RECRUITER)
  @Operation(
      summary = "La bolsa de preguntas estándar",
      description =
          "Las activas, por categoría. Para usar una se copia a la vacante con su `id` como"
              + " `originId` (BR-APPQ-11); la copia no cambia aunque la bolsa cambie.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las preguntas activas.")
  @JobWriteResponses
  public List<StandardQuestionsContract.Question> standardQuestions(Principal principal) {
    return list.execute(caller(principal)).stream()
        .map(StandardQuestionsContract.Question::from)
        .toList();
  }

  @GetMapping(ADMIN)
  @Operation(
      summary = "La bolsa estándar completa, para operadores",
      description =
          "También las retiradas, y si esta cuenta puede cambiarlas ahora (bandera"
              + " `application-questions`).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Todas las preguntas.")
  @JobWriteResponses
  public StandardQuestionsContract.Bank allStandardQuestions(Principal principal) {
    return StandardQuestionsContract.Bank.from(manage.list(caller(principal)));
  }

  @PostMapping(ADMIN)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Añadir una pregunta a la bolsa estándar",
      description =
          "Queda en la auditoría sin su texto. Mientras la función esté en piloto, solo para los"
              + " operadores que lo tienen.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "201", description = "Añadida.")
  @JobWriteResponses
  public StandardQuestionsContract.Question createStandardQuestion(
      Principal principal, @RequestBody StandardQuestionsContract.Write body) {
    return StandardQuestionsContract.Question.from(
        manage.create(new CreateStandardQuestionCommand(caller(principal), body.draft())));
  }

  @PutMapping(ADMIN + "/{id}")
  @Operation(
      summary = "Corregir una pregunta de la bolsa estándar",
      description = "Las vacantes que ya la copiaron no cambian (BR-APPQ-11).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Corregida.")
  @JobWriteResponses
  public StandardQuestionsContract.Question updateStandardQuestion(
      Principal principal,
      @PathVariable String id,
      @RequestBody StandardQuestionsContract.Write body) {
    return StandardQuestionsContract.Question.from(
        manage.update(
            new UpdateStandardQuestionCommand(
                caller(principal), questionId(id), version(body.version()), body.draft())));
  }

  @PostMapping(RETIREMENT)
  @Operation(
      summary = "Retirar una pregunta de la bolsa estándar",
      description =
          "Deja de ofrecerse; nunca se borra, porque las copias recuerdan de dónde vinieron.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Retirada.")
  @JobWriteResponses
  public StandardQuestionsContract.Question retireStandardQuestion(
      Principal principal,
      @PathVariable String id,
      @RequestBody StandardQuestionsContract.Version body) {
    return StandardQuestionsContract.Question.from(manage.retire(status(principal, id, body)));
  }

  @PostMapping(RESTORATION)
  @Operation(
      summary = "Devolver una pregunta retirada a la bolsa estándar",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "De nuevo en la bolsa.")
  @JobWriteResponses
  public StandardQuestionsContract.Question restoreStandardQuestion(
      Principal principal,
      @PathVariable String id,
      @RequestBody StandardQuestionsContract.Version body) {
    return StandardQuestionsContract.Question.from(manage.restore(status(principal, id, body)));
  }

  private static StandardQuestionStatusCommand status(
      Principal principal, String id, StandardQuestionsContract.Version body) {
    return new StandardQuestionStatusCommand(
        caller(principal), questionId(id), version(body == null ? null : body.version()));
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
