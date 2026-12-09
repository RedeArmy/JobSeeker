package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static com.usac.jobseeker.ats.infrastructure.adapter.in.web.AtsApiDocs.ERROR_ENVELOPE;

import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileQuery;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileUseCase;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileCommand;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Los archivos con que se responde una pregunta de archivo (BR-APPQ-01, ADR-0021, TDD de job §10.9
 * sub-paso 6). Delgado y sin lógica: la identidad sale del token y todo lo demás lo decide el caso
 * de uso. La subida es `multipart`, lo que la pone bajo la política de límite `upload` sin
 * configurar la ruta. La descarga responde `302` a una URL firmada de 5 minutos y con `no-store`:
 * la URL es un secreto al portador mientras vive.
 */
@RestController
@Tag(name = "ats", description = "Postulaciones y pipeline del reclutador (módulo ats).")
public class AnswerFileController {

  private static final String BEARER = "bearer";

  private final UploadAnswerFileUseCase upload;
  private final DownloadAnswerFileUseCase download;

  public AnswerFileController(UploadAnswerFileUseCase upload, DownloadAnswerFileUseCase download) {
    this.upload = upload;
    this.download = download;
  }

  /** Lo que se sabe de un archivo subido; su `id` es el valor de la respuesta. */
  @Schema(name = "AnswerFile")
  public record Uploaded(
      UUID id, String name, String mediaType, long sizeBytes, Instant uploadedAt) {

    static Uploaded from(AnswerFileView view) {
      return new Uploaded(
          view.id(), view.name(), view.mediaType(), view.sizeBytes(), view.uploadedAt());
    }
  }

  @PostMapping(path = "/api/v1/ats/answer-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Subir un archivo para responder una pregunta",
      description =
          "PDF, DOCX sin macros, PNG o JPEG de hasta 5 MB. Se valida por su contenido y se escanea"
              + " con el antivirus antes de guardarlo. Devuelve un `id`: se envía como único valor"
              + " de la respuesta a la pregunta de tipo `FILE_UPLOAD`, al postular o al responder"
              + " una solicitud de información. Un archivo sin usar se borra solo a las 24 horas.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(
      responseCode = "201",
      description = "El archivo, listo para usarse en una respuesta.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "Sin la capacidad de candidato (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "422",
      description =
          "El archivo no se acepta (`FILE_REJECTED`): `TOO_LARGE`, `UNSUPPORTED_TYPE`,"
              + " `MALWARE_DETECTED` o `LIMIT_REACHED` (demasiados sin usar).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "503",
      description = "El almacén o el antivirus no responden (`UPSTREAM_UNAVAILABLE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ResponseEntity<Uploaded> uploadFile(
      Principal principal, @RequestPart(name = "file", required = false) MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ValidationFailedException(List.of(new FieldViolation("file", "REQUIRED")));
    }
    var view =
        upload.execute(
            new UploadAnswerFileCommand(
                caller(principal), file.getOriginalFilename(), bytes(file)));
    return ResponseEntity.status(HttpStatus.CREATED).body(Uploaded.from(view));
  }

  @GetMapping("/api/v1/ats/applications/{id}/answer-files/{fileId}/download")
  @Operation(
      summary = "Descargar un archivo de respuesta",
      description =
          "Para el candidato de la postulación y para quien gestiona su vacante; para cualquier"
              + " otro no existe. Redirige (`302`) a una URL firmada que caduca a los 5 minutos y"
              + " obliga a descargar el archivo.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "302", description = "Redirección a la URL firmada.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "No existe, o no es de una postulación suya.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "410",
      description = "El titular eliminó su cuenta: el archivo ya no existe (`RESOURCE_GONE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "503",
      description = "El almacén no responde (`UPSTREAM_UNAVAILABLE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ResponseEntity<Void> downloadFile(
      Principal principal, @PathVariable String id, @PathVariable String fileId) {
    var url =
        download.execute(
            new DownloadAnswerFileQuery(caller(principal), idOrNotFound(id), idOrNotFound(fileId)));
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(url)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  // Un identificador mal formado es algo que no existe, no un error de formato: no se distingue
  // de uno ajeno.
  private static UUID idOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }

  private static byte[] bytes(MultipartFile file) {
    try {
      return file.getBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
