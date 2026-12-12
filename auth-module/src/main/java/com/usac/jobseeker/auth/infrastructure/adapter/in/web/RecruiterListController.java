package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersQuery;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersUseCase;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterPage;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** La cola de verificación del operador (BR-ACCT-11). Para los demás no existe: `404`. */
@RestController
@Tag(name = "auth", description = "Cuenta y capacidades.")
public class RecruiterListController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final ListRecruitersUseCase list;

  public RecruiterListController(ListRecruitersUseCase list) {
    this.list = list;
  }

  /** Solo identificadores y fechas. */
  @Schema(name = "RecruiterPage", description = "Cuentas reclutadoras en un estado.")
  public record Response(List<Item> content, boolean hasNext) {

    /** Una cuenta reclutadora. */
    @Schema(name = "RecruiterPageItem")
    public record Item(
        String accountId,
        String since,
        @Schema(allowableValues = {"NONE", "COMPANY", "INDEPENDENT"}) String badge,
        @Schema(description = "Cómo se verificó; nulo si no lo está.") String method,
        @Schema(description = "Quien la avaló perdió la verificación: un operador debe decidir.")
            boolean needsReview) {}

    static Response from(RecruiterPage page) {
      return new Response(
          page.items().stream()
              .map(
                  r ->
                      new Item(
                          r.account().value().toString(),
                          r.since().toString(),
                          r.badge().name(),
                          r.method() == null ? null : r.method().name(),
                          r.needsReview()))
              .toList(),
          page.hasNext());
    }
  }

  @GetMapping("/api/v1/admin/recruiters")
  @Operation(
      summary = "Cuentas reclutadoras por estado de verificación",
      description =
          "Solo operadores de la plataforma. De la que lleva más tiempo a la más reciente.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Una página de cuentas.")
  @ApiResponse(
      responseCode = "400",
      description = "`status`, `page` o `size` no válidos.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "La cuenta no es operadora.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public Response recruiters(
      Principal principal,
      @RequestParam(name = "status", defaultValue = "UNVERIFIED") RecruiterVerification status,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    AccountId operator = new AccountId(UUID.fromString(principal.getName()));
    return Response.from(list.execute(new ListRecruitersQuery(operator, status, page, size)));
  }
}
