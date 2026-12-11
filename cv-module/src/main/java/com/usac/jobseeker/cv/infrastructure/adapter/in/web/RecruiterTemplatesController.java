package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesCommand;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Las plantillas de marca del reclutador (BR-CVGEN-01 a 03). Delgado y sin lógica: la identidad
 * sale del token y la plantilla de otro es `404`. El logo es `multipart`, así que queda bajo la
 * política de límite `upload`. Detrás de la bandera `cv-generator`.
 */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class RecruiterTemplatesController {

  private static final String PATH = "/api/v1/me/recruiter-templates";

  private final ListRecruiterTemplatesUseCase list;
  private final ManageRecruiterTemplatesUseCase manage;

  public RecruiterTemplatesController(
      ListRecruiterTemplatesUseCase list, ManageRecruiterTemplatesUseCase manage) {
    this.list = list;
    this.manage = manage;
  }

  @Schema(name = "RecruiterTemplateRequest")
  public record Request(
      @Schema(description = "Nombre interno, hasta 80 caracteres.") String name,
      @Schema(description = "Nombre de empresa que se muestra en el CV, opcional.")
          String displayName,
      @Schema(description = "`#RRGGBB`; vacío es el color por omisión.", example = "#1f2937")
          String primaryColor,
      @Schema(description = "`#RRGGBB`; vacío es el color por omisión.", example = "#6b7280")
          String secondaryColor,
      @Schema(description = "Pie de página de una línea, opcional.") String footer,
      @Schema(description = "La versión leída; en la creación se ignora.") Long version) {}

  @Schema(name = "RecruiterTemplate")
  public record Item(
      UUID id,
      String name,
      String displayName,
      String primaryColor,
      String secondaryColor,
      String footer,
      boolean hasLogo,
      long version,
      Instant updatedAt) {
    static Item of(RecruiterTemplateView v) {
      return new Item(
          v.id(),
          v.name(),
          v.displayName(),
          v.primaryColor(),
          v.secondaryColor(),
          v.footer(),
          v.hasLogo(),
          v.version(),
          v.updatedAt());
    }
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Mis plantillas de marca",
      description =
          "Solo las del reclutador: nadie más las ve, tampoco el candidato (BR-CVGEN-03).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las plantillas, de la más antigua.")
  @Errors
  public List<Item> mine(Principal principal) {
    return items(list.execute(caller(principal)));
  }

  @PostMapping(PATH)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Crear una plantilla de marca",
      description = "Hasta 10 por reclutador. Devuelve todas las plantillas.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "201", description = "Las plantillas, con la nueva.")
  @Errors
  public List<Item> create(Principal principal, @RequestBody Request body) {
    return items(
        manage.execute(
            new ManageRecruiterTemplatesCommand.Create(
                caller(principal),
                body.name(),
                body.displayName(),
                body.primaryColor(),
                body.secondaryColor(),
                body.footer())));
  }

  @PutMapping(PATH + "/{id}")
  @Operation(
      summary = "Editar una plantilla propia",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las plantillas, con el cambio.")
  @Errors
  public List<Item> update(
      Principal principal, @PathVariable String id, @RequestBody Request body) {
    return items(
        manage.execute(
            new ManageRecruiterTemplatesCommand.Update(
                caller(principal),
                templateId(id),
                body.name(),
                body.displayName(),
                body.primaryColor(),
                body.secondaryColor(),
                body.footer(),
                version(body.version()))));
  }

  @DeleteMapping(PATH + "/{id}")
  @Operation(
      summary = "Borrar una plantilla propia",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las plantillas que quedan.")
  @Errors
  public List<Item> delete(Principal principal, @PathVariable String id) {
    return items(
        manage.execute(
            new ManageRecruiterTemplatesCommand.Delete(caller(principal), templateId(id))));
  }

  @PutMapping(path = PATH + "/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Poner el logo de una plantilla",
      description =
          "PNG o JPEG de hasta 2 MB. Se escanea con el antivirus, se reduce y se vuelve a codificar"
              + " (se pierden los metadatos).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las plantillas, con el logo.")
  @ApiResponse(
      responseCode = "422",
      description = "La imagen no se acepta (`FILE_REJECTED`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @Errors
  public List<Item> setLogo(
      Principal principal,
      @PathVariable String id,
      @RequestPart(name = "file", required = false) MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ValidationFailedException(List.of(new FieldViolation("file", "REQUIRED")));
    }
    return items(
        manage.execute(
            new ManageRecruiterTemplatesCommand.SetLogo(
                caller(principal), templateId(id), ProfilePhotoController.bytes(file))));
  }

  @DeleteMapping(PATH + "/{id}/logo")
  @Operation(
      summary = "Quitar el logo de una plantilla",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las plantillas, sin el logo.")
  @Errors
  public List<Item> removeLogo(Principal principal, @PathVariable String id) {
    return items(
        manage.execute(
            new ManageRecruiterTemplatesCommand.RemoveLogo(caller(principal), templateId(id))));
  }

  static UUID templateId(String raw) {
    try {
      return UUID.fromString(raw == null ? "" : raw.strip());
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  private static List<Item> items(List<RecruiterTemplateView> views) {
    return views.stream().map(Item::of).toList();
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description = "Algún dato no es válido o ya hay 10 (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de reclutador (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "La función está apagada o la plantilla no es tuya.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "Otra edición se guardó antes (`STALE_STATE`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @interface Errors {}
}
