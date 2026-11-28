package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

/**
 * Textos de la documentación OpenAPI que se repiten en las operaciones de `ats`. Las anotaciones
 * solo admiten constantes, y repetir el mismo literal es la forma más fácil de que dos operaciones
 * acaben describiéndose distinto.
 */
final class AtsApiDocs {

  /** El sobre estándar de error, declarado una vez en `app` (`OpenApiConfiguration`). */
  static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  static final String OK = "200";

  private AtsApiDocs() {}
}
