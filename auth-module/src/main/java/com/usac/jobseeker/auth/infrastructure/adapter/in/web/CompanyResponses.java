package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Los errores comunes de las rutas de empresa y respaldo, declarados una vez para el contrato. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(
    responseCode = "400",
    description = "Algún dato no es válido (`VALIDATION_FAILED`, con el detalle por campo).",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "401",
    description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "403",
    description = "La cuenta no puede actuar o no tiene la capacidad de reclutador.",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "404",
    description = "Lo pedido no existe para quien llama (o quien llama no es operador).",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "409",
    description = "`INVALID_STATE` si la operación no aplica al estado de la pertenencia.",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
@ApiResponse(
    responseCode = "429",
    description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
    content = @Content(schema = @Schema(ref = CompanyResponses.ENVELOPE)))
public @interface CompanyResponses {

  String ENVELOPE = "#/components/schemas/ErrorEnvelope";
}
