package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile.GetMyRecruiterProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileView;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileCommand;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lo que el perfil de reclutador añade al profesional (BR-ACCT-07): empresa y especialización.
 * Delgado y sin lógica: la identidad sale del token y la capacidad de reclutador la exige el caso
 * de uso. La experiencia, la formación y la foto se editan en el perfil profesional compartido.
 */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class RecruiterProfileController {

  private static final String PATH = "/api/v1/me/recruiter-profile";

  private final GetMyRecruiterProfileUseCase get;
  private final SaveRecruiterProfileUseCase saver;

  public RecruiterProfileController(
      GetMyRecruiterProfileUseCase get, SaveRecruiterProfileUseCase saver) {
    this.get = get;
    this.saver = saver;
  }

  @Schema(name = "SaveRecruiterProfileRequest")
  public record Request(
      @Schema(description = "Empresa o agencia, opcional, hasta 120 caracteres.") String company,
      @Schema(description = "Hasta 8 áreas de hasta 40 caracteres, sin repetirse.")
          List<String> specializations,
      @Schema(description = "0 si aún no existe; si no, la versión leída.") Long version) {}

  @Schema(name = "RecruiterProfile")
  public record Response(String company, List<String> specializations, long version) {
    static Response of(RecruiterProfileView view) {
      return new Response(view.company(), view.specializations(), view.version());
    }
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Mi perfil de reclutador",
      description = "Con `version` 0 si aún no lo guardaste.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Empresa y especialización.")
  @CandidateWriteResponses
  public Response mine(Principal principal) {
    return Response.of(get.execute(caller(principal)));
  }

  @PutMapping(PATH)
  @Operation(
      summary = "Guardar mi empresa y especialización",
      description =
          "Es lo que otras personas ven junto a tu nombre cuando tienes una vacante publicada"
              + " (BR-ACCT-08). Requiere la capacidad de reclutador.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "El perfil con su versión nueva.")
  @CandidateWriteResponses
  public Response save(Principal principal, @RequestBody Request body) {
    return Response.of(
        saver.execute(
            new SaveRecruiterProfileCommand(
                caller(principal),
                body.company(),
                body.specializations(),
                version(body.version()))));
  }
}
