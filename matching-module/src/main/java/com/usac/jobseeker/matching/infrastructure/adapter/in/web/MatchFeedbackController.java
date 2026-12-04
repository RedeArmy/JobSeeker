package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.listmatchfeedback.FeedbackPair;
import com.usac.jobseeker.matching.application.usecase.listmatchfeedback.ListMatchFeedbackUseCase;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackCommand;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * La valoración de un puntaje (REQ-R-13, BR-MATCH-11): el reclutador sobre un sugerido, el
 * candidato sobre el suyo, y la lista para operadores con la que se eligen pares a etiquetar
 * (TD-037).
 */
@RestController
@Tag(name = "matching")
public class MatchFeedbackController {

  private static final String ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String BEARER = "bearer";
  private static final String UNAUTHORIZED = "401";
  private static final String NO_TOKEN = "Falta el token, o no vale.";
  private static final String TOO_MANY = "429";
  private static final String RATE_LIMITED =
      "Se superó el límite de peticiones; reintentar tras `Retry-After`.";

  private final RecordMatchFeedbackUseCase recordFeedback;
  private final ListMatchFeedbackUseCase list;

  public MatchFeedbackController(
      RecordMatchFeedbackUseCase recordFeedback, ListMatchFeedbackUseCase list) {
    this.recordFeedback = recordFeedback;
    this.list = list;
  }

  /** El veredicto y su motivo. */
  @Schema(name = "MatchFeedback", description = "Si el puntaje fue útil y por qué.")
  public record Body(
      @Schema(description = "`USEFUL` o `NOT_USEFUL`.") String verdict,
      @Schema(
              description =
                  "La dimensión que acierta o falla: `SKILLS`, `EXPERIENCE`, `EDUCATION`,"
                      + " `LOCATION_MODALITY`, `SALARY`, `LANGUAGES` u `OTHER`. Obligatorio con"
                      + " `NOT_USEFUL`.")
          String reason) {}

  @PutMapping("/api/v1/matching/jobs/{jobId}/suggestions/{candidateProfileId}/feedback")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Valorar el puntaje de un candidato sugerido",
      description =
          "Solo de un perfil que se me mostró como sugerido para esta vacante. No cambia el"
              + " puntaje ni se usa como etiqueta.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "Valoración guardada; reemplaza la anterior.")
  @ApiResponse(
      responseCode = "400",
      description = "`VALIDATION_FAILED`: veredicto o motivo fuera de la lista, o falta el motivo.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = UNAUTHORIZED,
      description = NO_TOKEN,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no es reclutadora o no está verificada.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "Ese perfil no se me mostró para esta vacante.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = TOO_MANY,
      description = RATE_LIMITED,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public void rateSuggestion(
      Principal principal,
      @PathVariable UUID jobId,
      @PathVariable UUID candidateProfileId,
      @RequestBody Body body) {
    recordFeedback.execute(
        new RecordMatchFeedbackCommand(
            caller(principal), true, jobId, candidateProfileId, body.verdict(), body.reason()));
  }

  @PutMapping("/api/v1/matching/jobs/{jobId}/score/feedback")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Valorar mi puntaje con una vacante",
      description = "Solo si ya consulté mi puntaje con esa vacante.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "Valoración guardada; reemplaza la anterior.")
  @ApiResponse(
      responseCode = "400",
      description = "`VALIDATION_FAILED`: veredicto o motivo fuera de la lista, o falta el motivo.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = UNAUTHORIZED,
      description = NO_TOKEN,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No hay un puntaje mío con esa vacante.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = TOO_MANY,
      description = RATE_LIMITED,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public void rateMyScore(Principal principal, @PathVariable UUID jobId, @RequestBody Body body) {
    recordFeedback.execute(
        new RecordMatchFeedbackCommand(
            caller(principal), false, jobId, null, body.verdict(), body.reason()));
  }

  @GetMapping("/api/v1/admin/matching/feedback")
  @Operation(
      summary = "Valoraciones de puntajes, para elegir qué pares etiquetar",
      description =
          "Solo operadores. Sin cuentas. Los desacuerdos primero: los dos lados opinan distinto,"
              + " «no útil» con un puntaje alto o «útil» con uno bajo (TD-037).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "Las valoraciones, desacuerdos primero.")
  @ApiResponse(
      responseCode = UNAUTHORIZED,
      description = NO_TOKEN,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "Quien llama no es operador.",
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  @ApiResponse(
      responseCode = TOO_MANY,
      description = RATE_LIMITED,
      content = @Content(schema = @Schema(ref = ENVELOPE)))
  public List<FeedbackPair> feedback(
      Principal principal, @RequestParam(defaultValue = "200") int limit) {
    return list.execute(caller(principal), limit);
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
