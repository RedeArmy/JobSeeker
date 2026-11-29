package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Las respuestas de error que comparten los movimientos del reclutador, declaradas una vez. Todas
 * usan el sobre estándar de error, que `app` declara en un solo lugar.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ApiResponse(
    responseCode = "400",
    description =
        "Falta la versión, o un valor no es válido; o un descarte sin motivo (`VALIDATION_FAILED`).",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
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
    description = "No existe, o su vacante es de otro reclutador o está eliminada.",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@ApiResponse(
    responseCode = "409",
    description =
        "`STALE_STATE` si otro cambio llegó antes; `INVALID_TRANSITION` si el movimiento no aplica a"
            + " su estado; `INVALID_STATE` si la vacante no lo permite (reabrir en una archivada).",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@ApiResponse(
    responseCode = "429",
    description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
    content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
@interface MoveResponses {}
