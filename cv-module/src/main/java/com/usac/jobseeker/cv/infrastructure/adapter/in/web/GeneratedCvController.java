package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.savegeneratedcv.SaveGeneratedCvUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * El CV propio generado desde el perfil (BR-CVGEN-05, `tdd/cv-module.md` §10.11). Delgado y sin
 * lógica. Detrás de la bandera `cv-generator`: apagada, responde `404`.
 */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class GeneratedCvController {

  private static final String PATH = "/api/v1/me/candidate-profile/cv/generated";

  private final GenerateMyCvUseCase generate;
  private final SaveGeneratedCvUseCase save;

  public GeneratedCvController(GenerateMyCvUseCase generate, SaveGeneratedCvUseCase save) {
    this.generate = generate;
    this.save = save;
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Descargar mi CV generado desde mi perfil",
      description =
          "Un PDF de una sola columna con mi perfil: no guarda nada. Sin la foto ni los datos de"
              + " búsqueda de empleo (salario, disponibilidad).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "El PDF.")
  @ApiResponse(
      responseCode = "422",
      description = "El PDF excede el tamaño permitido (`FILE_REJECTED`: `TOO_LARGE`).",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @CandidateWriteResponses
  public ResponseEntity<byte[]> download(Principal principal) {
    return pdf(generate.execute(caller(principal)));
  }

  @PostMapping(PATH)
  @Operation(
      summary = "Generar mi CV y guardarlo como una versión",
      description =
          "Con las mismas reglas que un archivo subido: antivirus, tope de 20 versiones y no"
              + " duplicar la vigente (si no cambió nada, devuelve la vigente).",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.CREATED, description = "La versión vigente.")
  @ApiResponse(
      responseCode = "422",
      description = "No se acepta (`FILE_REJECTED`): `TOO_LARGE` o `LIMIT_REACHED`.",
      content = @Content(schema = @Schema(ref = ApiDocs.ERROR_ENVELOPE)))
  @CandidateWriteResponses
  public ResponseEntity<CvFileResponse> saveAsVersion(Principal principal) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(CvFileResponse.from(save.execute(caller(principal))));
  }

  /** Un archivo para bajar, con tipo fijo y sin caché: lleva datos personales. */
  static ResponseEntity<byte[]> pdf(GeneratedCv cv) {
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
}
