package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;

import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesCommand;
import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesUseCase;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Los nombres con que un operador hace que se reconozca una empresa en los empleos declarados
 * (ADR-0024 enmienda 1, ADR-0035 D4). Delgado y sin lógica: el operador sale del token. Para quien
 * no es operador, o con la bandera apagada, el canal no existe (`404`).
 */
@RestController
@Tag(name = "auth", description = "Cuenta e identidad (módulo auth).")
public class CompanyAliasController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final ManageCompanyAliasesUseCase aliases;

  public CompanyAliasController(ManageCompanyAliasesUseCase aliases) {
    this.aliases = aliases;
  }

  @Schema(name = "CompanyAlias")
  public record AliasResponse(String key, String alias, boolean ownName) {}

  @PutMapping("/api/v1/admin/companies/{companyId}/aliases")
  @Operation(
      summary = "Aprobar un alias para una empresa",
      description =
          "Solo operadores. El alias se compara sin mayúsculas, acentos ni formas legales y es de"
              + " una sola empresa. Repetir lo mismo no cambia nada. Vuelve a enlazar los empleos"
              + " declarados que coinciden.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Los nombres de la empresa.")
  @Errors
  public List<AliasResponse> add(
      Principal principal, @PathVariable String companyId, @RequestParam String alias) {
    return respond(
        aliases.execute(
            new ManageCompanyAliasesCommand(caller(principal), company(companyId), alias, true)));
  }

  @DeleteMapping("/api/v1/admin/companies/{companyId}/aliases")
  @Operation(
      summary = "Quitar un alias de una empresa",
      description = "El nombre propio de la empresa no se puede quitar.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Los nombres que quedan.")
  @Errors
  public List<AliasResponse> remove(
      Principal principal, @PathVariable String companyId, @RequestParam String alias) {
    return respond(
        aliases.execute(
            new ManageCompanyAliasesCommand(caller(principal), company(companyId), alias, false)));
  }

  private static List<AliasResponse> respond(
      List<com.usac.jobseeker.auth.application.support.CompanyAliasStorePort.Alias> found) {
    return found.stream().map(a -> new AliasResponse(a.key(), a.alias(), a.ownName())).toList();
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
      description = "El alias no vale (`VALIDATION_FAILED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description =
          "Quien llama no es operador, la función está apagada, o la empresa o el alias no existen.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "409",
      description = "El nombre ya es de otra empresa (`ALREADY_EXISTS`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @interface Errors {}
}
