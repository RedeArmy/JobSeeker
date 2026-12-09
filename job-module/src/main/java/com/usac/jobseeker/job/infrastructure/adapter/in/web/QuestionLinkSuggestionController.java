package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionLinkSuggestions;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkCommand;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * La sugerencia del vínculo de una pregunta (BR-APPQ-04). Es un `POST` aunque no guarde nada: llama
 * al modelo, así que va con la política de escritura del límite de peticiones.
 */
@RestController
@Tag(name = "job")
public class QuestionLinkSuggestionController {

  private final SuggestQuestionLinkUseCase suggest;

  public QuestionLinkSuggestionController(SuggestQuestionLinkUseCase suggest) {
    this.suggest = suggest;
  }

  /** El texto de la pregunta, tal como lo escribió el reclutador. */
  @Schema(name = "QuestionLinkSuggestionRequest")
  public record Request(String prompt) {}

  /**
   * @param available falso si el modelo no respondió; se vincula a mano
   */
  @Schema(name = "QuestionLinkSuggestions")
  public record Response(boolean available, List<Suggested> suggestions) {

    static Response from(QuestionLinkSuggestions found) {
      return new Response(
          found.available(),
          found.suggestions().stream()
              .map(s -> new Suggested(s.field().name(), s.similarity()))
              .toList());
    }
  }

  /**
   * @param similarity el coseno con la descripción del campo; ordena, no es una probabilidad
   */
  @Schema(name = "QuestionLinkSuggestion")
  public record Suggested(String field, double similarity) {}

  @PostMapping("/api/v1/job/question-link-suggestions")
  @Operation(
      summary = "Sugerir a qué dato del perfil vincular una pregunta",
      description =
          "Hasta 3 campos del perfil parecidos al texto, del más al menos parecido (BR-APPQ-04)."
              + " Nunca se aplica: para usarlo, se guarda la pregunta con ese campo y"
              + " `mappingSource: AI_SUGGESTED_ACCEPTED`. Sin el modelo responde"
              + " `available: false`. Mientras la función esté en piloto, solo para las cuentas"
              + " que lo tienen (`404` para las demás).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las sugerencias, quizá ninguna.")
  @JobWriteResponses
  public Response suggestQuestionLink(Principal principal, @RequestBody Request body) {
    return Response.from(
        suggest.execute(
            new SuggestQuestionLinkCommand(
                caller(principal), body == null ? null : body.prompt())));
  }
}
