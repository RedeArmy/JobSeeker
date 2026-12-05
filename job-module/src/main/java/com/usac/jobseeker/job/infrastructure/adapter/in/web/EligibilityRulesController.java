package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesQuery;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesCommand;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las reglas de elegibilidad de una vacante propia (BR-ELIG-01 a 08). Solo su dueño las ve y las
 * cambia; para cualquier otro la vacante no existe (`404`, BR-VIS-03). Las reglas son un filtro
 * aparte del score y no lo cambian (BR-ELIG-06).
 */
@RestController
@Tag(name = "job", description = "Vacantes y su ciclo de vida (módulo job).")
public class EligibilityRulesController {

  private static final String PATH = "/api/v1/job/postings/{id}/eligibility-rules";

  private final GetEligibilityRulesUseCase get;
  private final ManageEligibilityRulesUseCase manage;

  public EligibilityRulesController(
      GetEligibilityRulesUseCase get, ManageEligibilityRulesUseCase manage) {
    this.get = get;
    this.manage = manage;
  }

  @GetMapping(PATH)
  @Operation(
      summary = "Ver las reglas de elegibilidad de una vacante propia",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las reglas y la versión de la vacante.")
  @JobWriteResponses
  public EligibilityRulesContract.Rules rules(Principal principal, @PathVariable String id) {
    return EligibilityRulesContract.Rules.from(
        get.execute(new GetEligibilityRulesQuery(caller(principal), postingId(id))));
  }

  @PutMapping(PATH)
  @Operation(
      summary = "Reemplazar las reglas de elegibilidad de una vacante propia",
      description =
          "Envía el conjunto completo que debe quedar (hasta 20): crear, modificar, activar y"
              + " desactivar es enviar lo que debe quedar. No es retroactivo: las postulaciones ya"
              + " enviadas se conservan (BR-ELIG-07). No se puede en una vacante archivada"
              + " (`409 INVALID_STATE`). Avanza la versión de la vacante.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Reglas reemplazadas.")
  @JobWriteResponses
  public EligibilityRulesContract.Rules replace(
      Principal principal,
      @PathVariable String id,
      @RequestBody EligibilityRulesContract.Replace body) {
    return EligibilityRulesContract.Rules.from(
        manage.execute(
            new ManageEligibilityRulesCommand(
                caller(principal), postingId(id), version(body.version()), body.drafts())));
  }
}
