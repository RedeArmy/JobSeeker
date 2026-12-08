package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Las preguntas de postulación de una vacante propia en la API (TDD de job §10.9). */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class ApplicationQuestionsController {

  private static final String PATH = "/api/v1/job/postings/{id}/questions";

  private final GetApplicationQuestionsUseCase get;
  private final ManageApplicationQuestionsUseCase manage;

  public ApplicationQuestionsController(
      GetApplicationQuestionsUseCase get, ManageApplicationQuestionsUseCase manage) {
    this.get = get;
    this.manage = manage;
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Ver las preguntas de postulación de una vacante propia",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(
      responseCode = ApiDocs.OK,
      description = "Las preguntas, si se pueden cambiar ahora y la versión de la vacante.")
  @JobWriteResponses
  public ApplicationQuestionsContract.Questions questions(
      Principal principal, @PathVariable String id) {
    return ApplicationQuestionsContract.Questions.from(
        get.execute(new GetApplicationQuestionsQuery(caller(principal), postingId(id))));
  }

  @PutMapping(PATH)
  @Operation(
      summary = "Reemplazar las preguntas de postulación de una vacante propia",
      description =
          "Envía el formulario completo que debe quedar (hasta 20 preguntas). No es retroactivo:"
              + " cada postulación ya enviada conserva las preguntas que se le hicieron"
              + " (BR-APPQ-13). No se puede en una vacante archivada (`409 INVALID_STATE`) y,"
              + " mientras la función esté en piloto, solo para las cuentas que lo tienen (`404`"
              + " para las demás). Avanza la versión de la vacante.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Preguntas reemplazadas.")
  @JobWriteResponses
  public ApplicationQuestionsContract.Questions replace(
      Principal principal,
      @PathVariable String id,
      @RequestBody ApplicationQuestionsContract.Replace body) {
    return ApplicationQuestionsContract.Questions.from(
        manage.execute(
            new ManageApplicationQuestionsCommand(
                caller(principal), postingId(id), version(body.version()), body.drafts())));
  }
}
