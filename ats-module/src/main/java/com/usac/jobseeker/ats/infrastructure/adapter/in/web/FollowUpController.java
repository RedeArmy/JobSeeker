package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpUseCase;
import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsUseCase;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpUseCase;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Solicitudes de información adicional sobre una postulación (BR-FUP-01 a 05): el reclutador las
 * pide y lee; el candidato las lee y responde. Ninguna cambia la postulación (BR-FUP-05).
 */
@RestController
@Tag(name = "ats")
public class FollowUpController {

  private static final String BY_APPLICATION = "/api/v1/ats/applications/{id}/follow-ups";

  private final RequestFollowUpUseCase request;
  private final AnswerFollowUpUseCase answering;
  private final ListFollowUpsUseCase list;

  public FollowUpController(
      RequestFollowUpUseCase request, AnswerFollowUpUseCase answer, ListFollowUpsUseCase list) {
    this.request = request;
    this.answering = answer;
    this.list = list;
  }

  /** Una pregunta: las de opción llevan sus opciones. */
  @Schema(name = "FollowUpQuestion")
  public record Question(
      String prompt, QuestionType type, Boolean required, List<String> options) {}

  @Schema(name = "FollowUpRequestBody")
  public record NewFollowUp(List<Question> items) {}

  @Schema(name = "FollowUpCreated")
  public record Created(UUID id) {}

  /** Las respuestas por posición: un valor, o varios para opción múltiple. */
  @Schema(name = "FollowUpAnswers")
  public record Answers(List<Answer> answers) {}

  @Schema(name = "FollowUpAnswer")
  public record Answer(Integer position, List<String> values) {}

  @PostMapping(BY_APPLICATION)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Pedir información adicional al candidato",
      description =
          "De 1 a 10 preguntas de texto, sí/no, número, opción o carga de archivo (el candidato"
              + " sube el archivo y responde con su `id`). Solo sobre una postulación en curso de una vacante mía, y a lo sumo 3"
              + " pendientes a la vez. El candidato recibe un aviso; no responder nunca bloquea el"
              + " proceso (BR-FUP-05).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "201", description = "Solicitud enviada.")
  @MoveResponses
  public Created requestFollowUp(
      Principal principal, @PathVariable UUID id, @RequestBody NewFollowUp body) {
    List<FollowUpRequest.ItemDraft> drafts =
        body == null || body.items() == null
            ? List.of()
            : body.items().stream().map(FollowUpController::draft).toList();
    return new Created(request.execute(new RequestFollowUpCommand(caller(principal), id, drafts)));
  }

  // Una pregunta nula llega al dominio como nula, que la rechaza con su campo (`items[i]`).
  private static FollowUpRequest.ItemDraft draft(Question q) {
    return q == null
        ? null
        : new FollowUpRequest.ItemDraft(q.prompt(), q.type(), q.required(), q.options());
  }

  @GetMapping(BY_APPLICATION)
  @Operation(
      summary = "Las solicitudes de información de una postulación",
      description =
          "Para su candidato o para quien gestiona la vacante; para cualquier otro no existe.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "De la más antigua a la más nueva.")
  @ApiResponse(
      responseCode = "404",
      description = "No existe o no es suya.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  public List<FollowUpView> followUps(Principal principal, @PathVariable UUID id) {
    return list.execute(new ListFollowUpsQuery(caller(principal), id));
  }

  @PostMapping("/api/v1/ats/follow-ups/{id}/answers")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Responder una solicitud de información",
      description =
          "Una sola vez y todas juntas; las obligatorias deben tener respuesta. No cambia la"
              + " postulación ni su elegibilidad (BR-FUP-05).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "204", description = "Respondida; quien la pidió recibe un aviso.")
  @ApiResponse(
      responseCode = "400",
      description = "Falta una obligatoria o un valor no vale (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No existe o no es de una postulación mía.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "Ya estaba respondida (`INVALID_STATE`).",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  public void answer(Principal principal, @PathVariable UUID id, @RequestBody Answers body) {
    Map<Integer, List<String>> values = new HashMap<>();
    if (body != null && body.answers() != null) {
      for (Answer a : body.answers()) {
        if (a == null || a.position() == null || values.containsKey(a.position())) {
          throw new ValidationFailedException(
              List.of(new FieldViolation("answers", "INVALID_VALUE")));
        }
        values.put(a.position(), a.values() == null ? List.of() : a.values());
      }
    }
    answering.execute(new AnswerFollowUpCommand(caller(principal), id, values));
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }
}
