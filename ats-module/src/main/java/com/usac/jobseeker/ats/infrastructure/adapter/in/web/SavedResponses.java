package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Los errores comunes a guardados e historial de la empresa. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ApiResponse(
    responseCode = "401",
    description = "Falta el token, o no vale.",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@ApiResponse(
    responseCode = "403",
    description = "Sin la capacidad de reclutador (`FORBIDDEN_CAPABILITY`).",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@ApiResponse(
    responseCode = "404",
    description = "La función está apagada, o no hay nada visible con ese identificador.",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@ApiResponse(
    responseCode = "429",
    description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@interface SavedResponses {}
