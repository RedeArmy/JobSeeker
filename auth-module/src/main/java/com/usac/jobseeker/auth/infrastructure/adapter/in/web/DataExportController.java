package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataQuery;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Descargar los propios datos por la API (REQ-C-05). Siempre los de la cuenta del token. */
@RestController
@Tag(name = "auth", description = "Cuenta y capacidades.")
public class DataExportController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final ExportMyDataUseCase export;

  public DataExportController(ExportMyDataUseCase export) {
    this.export = export;
  }

  @GetMapping("/api/v1/me/export")
  @Operation(
      summary = "Descargar mis datos",
      description =
          "Un ZIP con `datos.json` y los archivos que subiste. Solo datos de tu cuenta. Queda"
              + " auditado.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(
      responseCode = "200",
      description = "El paquete.",
      content = @Content(mediaType = "application/zip"))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Demasiadas exportaciones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public void download(Principal principal, HttpServletResponse response) throws IOException {
    ExportArchive.send(
        export.execute(new ExportMyDataQuery(new AccountId(UUID.fromString(principal.getName())))),
        response);
  }
}
