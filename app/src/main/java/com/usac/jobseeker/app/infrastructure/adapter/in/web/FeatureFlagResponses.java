package com.usac.jobseeker.app.infrastructure.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Las respuestas de error comunes a la API de banderas (ADR-0033), declaradas una vez. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(
    responseCode = "401",
    description = "Falta el token, o no vale.",
    content = @Content(schema = @Schema(ref = FeatureFlagResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "404",
    description = "Quien llama no es operador, o la bandera no existe.",
    content = @Content(schema = @Schema(ref = FeatureFlagResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "429",
    description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
    content = @Content(schema = @Schema(ref = FeatureFlagResponses.ENVELOPE)))
@interface FeatureFlagResponses {

  String ENVELOPE = "#/components/schemas/ErrorEnvelope";
}
