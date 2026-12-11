package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.caller;
import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;

import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvQuery;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvUseCase;
import com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates.ListBrandedCvTemplatesUseCase;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * El CV de marca de un postulante (BR-CVGEN-04, `tdd/cv-module.md` §10.11). Delgado y sin lógica:
 * la identidad sale del token y todo lo demás lo decide el caso de uso. Detrás de la bandera
 * `cv-generator`: apagada, responde `404`.
 */
@RestController
@Tag(name = "ats", description = "Pipeline del reclutador y postulaciones (módulo ats).")
public class BrandedCvController {

  private static final String PATH = "/api/v1/ats/applications/{id}/branded-cv";

  private final GenerateBrandedCvUseCase generator;
  private final ListBrandedCvTemplatesUseCase offered;

  public BrandedCvController(
      GenerateBrandedCvUseCase generate, ListBrandedCvTemplatesUseCase templates) {
    this.generator = generate;
    this.offered = templates;
  }

  @Schema(name = "BrandedCvRequest")
  public record Request(
      @Schema(description = "La plantilla de marca del reclutador.") String templateId,
      @Schema(
              description =
                  "Si el CV lleva correo y teléfono; por omisión no. Queda registrado (BR-CVGEN-04).")
          Boolean includeContact) {}

  @Schema(name = "BrandedCvTemplate")
  public record TemplateItem(UUID id, String name) {}

  @GetMapping(PATH + "/templates")
  @Operation(
      summary = "Las plantillas con que puedo generar el CV de esta postulación",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "Mis plantillas.")
  @Errors
  public List<TemplateItem> templates(Principal principal, @PathVariable String id) {
    return offered.execute(caller(principal), uuidOrNotFound(id)).stream()
        .map(t -> new TemplateItem(t.id(), t.name()))
        .toList();
  }

  @PostMapping(PATH)
  @Operation(
      summary = "Generar el CV de marca de un postulante",
      description =
          "Un PDF con la plantilla del reclutador, armado desde el perfil del candidato sin"
              + " alterarlo y sin foto. **Sin correo ni teléfono** salvo que se pida"
              + " `includeContact`; esa decisión queda registrada.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = AtsApiDocs.OK, description = "El PDF.")
  @Errors
  public ResponseEntity<byte[]> generate(
      Principal principal, @PathVariable String id, @RequestBody Request body) {
    if (body == null || body.templateId() == null) {
      throw new ValidationFailedException(List.of(new FieldViolation("templateId", "REQUIRED")));
    }
    return pdf(
        generator.execute(
            new GenerateBrandedCvQuery(
                caller(principal),
                uuidOrNotFound(id),
                uuidOrNotFound(body.templateId()),
                Boolean.TRUE.equals(body.includeContact()))));
  }

  /** Un archivo para bajar, con tipo fijo y sin caché: lleva datos personales. */
  static ResponseEntity<byte[]> pdf(BrandedCvPort.Rendered cv) {
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .cacheControl(CacheControl.noStore())
        .header("X-Content-Type-Options", "nosniff")
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(cv.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(cv.content());
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description = "Falta la plantilla (`VALIDATION_FAILED`).",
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
      description =
          "La función está apagada, la postulación no es de una vacante que gestionas, o la"
              + " plantilla no es tuya.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "422",
      description = "El PDF excede el tamaño permitido (`FILE_REJECTED`).",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = AtsApiDocs.ERROR_ENVELOPE)))
  @interface Errors {}
}
