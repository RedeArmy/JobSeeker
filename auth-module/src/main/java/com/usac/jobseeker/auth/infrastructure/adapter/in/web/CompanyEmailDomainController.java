package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;

import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsCommand;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsUseCase;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterUseCase;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lo que un operador decide de la verificación nueva (ADR-0029 y ADR-0024, enmiendas 1): los
 * dominios de correo de una empresa y la insignia de independiente. Delgado y sin lógica: el
 * operador sale del token. Para quien no es operador, o con la bandera apagada, el canal no existe
 * (`404`).
 */
@RestController
@Tag(name = "auth", description = "Cuenta e identidad (módulo auth).")
public class CompanyEmailDomainController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final ManageCompanyEmailDomainsUseCase domains;
  private final VerifyIndependentRecruiterUseCase independents;

  public CompanyEmailDomainController(
      ManageCompanyEmailDomainsUseCase domains, VerifyIndependentRecruiterUseCase independents) {
    this.domains = domains;
    this.independents = independents;
  }

  @Schema(name = "IndependentVerification")
  public record Independent(boolean changed) {}

  @PutMapping("/api/v1/admin/companies/{companyId}/email-domains/{domain}")
  @Operation(
      summary = "Aprobar un dominio de correo para una empresa",
      description =
          "Solo operadores. Los dominios genéricos (gmail, hotmail...) se rechazan y un dominio es"
              + " de una sola empresa. Repetir lo mismo no cambia nada.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Los dominios de la empresa.")
  @Errors
  public List<String> add(
      Principal principal, @PathVariable String companyId, @PathVariable String domain) {
    return domains.execute(
        new ManageCompanyEmailDomainsCommand(caller(principal), company(companyId), domain, true));
  }

  @DeleteMapping("/api/v1/admin/companies/{companyId}/email-domains/{domain}")
  @Operation(
      summary = "Quitar un dominio de correo de una empresa",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Los dominios que quedan.")
  @Errors
  public List<String> remove(
      Principal principal, @PathVariable String companyId, @PathVariable String domain) {
    return domains.execute(
        new ManageCompanyEmailDomainsCommand(caller(principal), company(companyId), domain, false));
  }

  @PutMapping("/api/v1/admin/recruiters/{accountId}/verification/independent")
  @Operation(
      summary = "Verificar a un reclutador como independiente",
      description =
          "Solo operadores, tras revisar identidad y actividad. La cuenta no puede pertenecer a una"
              + " empresa y nadie se verifica a sí mismo. Queda auditado.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Si cambió.")
  @Errors
  public Independent independent(Principal principal, @PathVariable String accountId) {
    return new Independent(
        independents.execute(
            new VerifyIndependentRecruiterCommand(
                caller(principal), AccountIds.target(accountId))));
  }

  private static UUID company(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description =
          "El dominio no vale o es genérico, o la cuenta tiene empresa (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description =
          "Quien llama no es operador, la función está apagada, o la empresa o la cuenta no existen.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @interface Errors {}
}
