package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.support.RecruiterProfileView;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * El perfil público de un reclutador (BR-ACCT-08), de solo lectura. Delgado y sin lógica: quién lo
 * ve lo decide el caso de uso. Detrás de la bandera `recruiter-public-profile`: apagada, todo
 * responde `404`.
 */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class RecruiterPublicController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final Duration CACHE = Duration.ofMinutes(5);

  private final GetRecruiterProfileUseCase profiles;

  public RecruiterPublicController(GetRecruiterProfileUseCase profiles) {
    this.profiles = profiles;
  }

  @Schema(name = "RecruiterPublicProfile")
  public record Profile(
      @Schema(description = "Identificador público del perfil; no es la cuenta.") UUID id,
      String fullName,
      String headline,
      String bio,
      String company,
      List<String> specializations,
      List<Experience> experience,
      List<Education> education,
      @Schema(description = "Si hay foto en `/app/recruiters/{id}/photo`.") boolean hasPhoto,
      @Schema(
              description = "La insignia de verificación: de empresa, de independiente o ninguna.",
              allowableValues = {"NONE", "COMPANY", "INDEPENDENT"})
          String badge) {

    static Profile of(RecruiterProfileView v) {
      return new Profile(
          v.publicId(),
          v.fullName(),
          v.headline(),
          v.bio(),
          v.company(),
          v.specializations(),
          v.experiences().stream().map(Experience::of).toList(),
          v.education().stream().map(Education::of).toList(),
          v.hasPhoto(),
          v.badge().name());
    }
  }

  @Schema(name = "RecruiterExperience")
  public record Experience(
      String company, String title, LocalDate start, LocalDate end, String description) {
    static Experience of(RecruiterCardPort.Experience e) {
      return new Experience(e.company(), e.title(), e.start(), e.end(), e.description());
    }
  }

  @Schema(name = "RecruiterEducation")
  public record Education(String institution, String degree, String level, LocalDate completion) {
    static Education of(RecruiterCardPort.Education e) {
      return new Education(e.institution(), e.degree(), e.level(), e.completion());
    }
  }

  @GetMapping("/api/v1/job/postings/{id}/recruiter")
  @Operation(
      summary = "Quién publicó una vacante que puedo ver",
      description =
          "Nombre, titular, foto, biografía, empresa, especialización, experiencia y formación."
              + " Nunca datos de contacto (BR-ACCT-08).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "El perfil público del reclutador.")
  @ApiResponse(
      responseCode = "404",
      description = "La función está apagada, la vacante no se ve o no está publicada.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Profile ofPosting(Principal principal, @PathVariable String id) {
    return Profile.of(profiles.ofPosting(caller(principal), postingId(id)));
  }

  @GetMapping("/api/v1/job/recruiters/{publicId}")
  @Operation(
      summary = "El perfil público de un reclutador",
      description = "Solo mientras tenga al menos una vacante publicada (BR-ACCT-08).",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "El perfil público del reclutador.")
  @ApiResponse(
      responseCode = "404",
      description = "La función está apagada, no existe o no tiene una vacante publicada.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Profile byPublicId(Principal principal, @PathVariable String publicId) {
    return Profile.of(profiles.byPublicId(caller(principal), uuidOrNotFound(publicId)));
  }

  @GetMapping("/api/v1/job/recruiters/{publicId}/photo")
  @Operation(
      summary = "La foto de un reclutador",
      description = "La imagen, con las mismas condiciones que el perfil. `404` si no hay foto.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "La imagen.")
  @ApiResponse(
      responseCode = "404",
      description = "No hay foto o el perfil no se puede ver.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public ResponseEntity<byte[]> photo(Principal principal, @PathVariable String publicId) {
    return image(profiles.photo(caller(principal), uuidOrNotFound(publicId)));
  }

  /** Tipo fijo y sin adivinar: la imagen ya se volvió a codificar al subirla (ADR-0021). */
  static ResponseEntity<byte[]> image(RecruiterCardPort.Photo photo) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(photo.mediaType()))
        .cacheControl(CacheControl.maxAge(CACHE).cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .body(photo.content());
  }
}
