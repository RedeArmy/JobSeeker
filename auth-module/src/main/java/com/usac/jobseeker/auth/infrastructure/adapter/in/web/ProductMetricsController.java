package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsQuery;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsUseCase;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.ProductMetrics;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Las métricas de éxito para un operador (REQ-P-07). Para los demás no existe: `404`. */
@RestController
@Tag(name = "auth", description = "Cuenta y capacidades.")
public class ProductMetricsController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final GetProductMetricsUseCase metrics;

  public ProductMetricsController(GetProductMetricsUseCase metrics) {
    this.metrics = metrics;
  }

  @GetMapping("/api/v1/admin/product-metrics")
  @Operation(
      summary = "Adopción, SUS y NPS",
      description =
          "Solo operadores. Cada cifra va con su n y su intervalo del 95 %; sin datos, es nula.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "En total, como candidato y como reclutador.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "La cuenta no es operadora.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ProductMetrics productMetrics(Principal principal) {
    return metrics.execute(
        new GetProductMetricsQuery(new AccountId(UUID.fromString(principal.getName()))));
  }
}
