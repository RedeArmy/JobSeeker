package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;
import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.target;

import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.GetRecruiterVerificationStatusUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.RecruiterVerificationStatus;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationUseCase;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * La verificación propia del reclutador (ADR-0029 enmienda 1): su estado e insignia, el correo
 * corporativo y los avales. Delgado y sin lógica: la identidad sale del token. Detrás de la bandera
 * `recruiter-email-verification`; apagada, el correo y los avales responden `404`.
 */
@RestController
@Tag(name = "auth", description = "Cuenta e identidad (módulo auth).")
public class RecruiterVerificationController {

  private static final String BEARER = "bearer";
  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";
  private static final String PATH = "/api/v1/me/recruiter-verification";

  private final GetRecruiterVerificationStatusUseCase status;
  private final RequestRecruiterEmailVerificationUseCase request;
  private final ConfirmRecruiterEmailVerificationUseCase confirm;
  private final EndorseRecruiterUseCase endorsements;

  public RecruiterVerificationController(
      GetRecruiterVerificationStatusUseCase status,
      RequestRecruiterEmailVerificationUseCase request,
      ConfirmRecruiterEmailVerificationUseCase confirm,
      EndorseRecruiterUseCase endorse) {
    this.status = status;
    this.request = request;
    this.confirm = confirm;
    this.endorsements = endorse;
  }

  @Schema(name = "RecruiterVerificationStatus")
  public record StatusResponse(
      @Schema(allowableValues = {"UNVERIFIED", "VERIFIED", "SUSPENDED"}) String state,
      @Schema(allowableValues = {"NONE", "COMPANY", "INDEPENDENT"}) String badge,
      @Schema(
              description = "Cómo se verificó; nulo si no lo está.",
              allowableValues = {
                "OPERATOR",
                "CORPORATE_EMAIL",
                "ENDORSEMENT",
                "INDEPENDENT_OPERATOR"
              })
          String method,
      boolean needsReview,
      boolean inCompany,
      List<String> emailDomains,
      boolean canEndorse,
      long endorsementsGiven,
      int maxEndorsements,
      List<UUID> unverifiedColleagues) {

    static StatusResponse of(RecruiterVerificationStatus s) {
      return new StatusResponse(
          s.state().name(),
          s.badge().name(),
          s.method() == null ? null : s.method().name(),
          s.needsReview(),
          s.inCompany(),
          s.emailDomains(),
          s.canEndorse(),
          s.endorsementsGiven(),
          s.maxEndorsements(),
          s.unverifiedColleagues().stream().map(a -> a.value()).toList());
    }
  }

  @Schema(name = "RecruiterEmailRequest")
  public record EmailRequest(
      @Schema(description = "Una dirección de un dominio aprobado para tu empresa.")
          String address) {}

  @Schema(name = "RecruiterEmailRequested")
  public record EmailRequested(Instant expiresAt) {}

  @Schema(name = "RecruiterEmailConfirmation")
  public record ConfirmRequest(
      @Schema(description = "La ficha del enlace del correo.") String token) {}

  @Schema(name = "RecruiterEmailConfirmed")
  public record Confirmed(boolean verified) {}

  @Schema(name = "RecruiterEndorsementRequest")
  public record EndorsementRequest(
      @Schema(description = "La cuenta de un colega de tu empresa.") String accountId) {}

  @GetMapping(PATH)
  @Operation(
      summary = "Mi verificación, mi insignia y las vías para lograrla",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "El estado de mi verificación.")
  @Errors
  public StatusResponse mine(Principal principal) {
    return StatusResponse.of(status.execute(caller(principal)));
  }

  @PostMapping(PATH + "/email")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Pedir el correo de verificación a una dirección de mi empresa",
      description =
          "La dirección debe ser de un dominio que un operador aprobó para tu empresa. Pedir otro"
              + " invalida el anterior; hasta 5 por día. El enlace llega a esa dirección y se abre"
              + " con tu sesión.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "202", description = "El correo se enviará; cuándo vence el enlace.")
  @Errors
  public EmailRequested requestEmail(Principal principal, @RequestBody EmailRequest body) {
    var result =
        request.execute(
            new RequestRecruiterEmailVerificationCommand(
                caller(principal), body == null ? null : body.address()));
    return new EmailRequested(result.expiresAt());
  }

  @PostMapping(PATH + "/email/confirm")
  @Operation(
      summary = "Confirmar el correo con la ficha del enlace",
      description =
          "Con la sesión de la misma cuenta que lo pidió. Cualquier motivo de rechazo responde"
              + " igual (`404`): ficha ajena, vencida, ya usada o reemplazada.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(
      responseCode = "200",
      description = "`verified` es verdadero si quedó verificada ahora.")
  @Errors
  public Confirmed confirmEmail(Principal principal, @RequestBody ConfirmRequest body) {
    return new Confirmed(
        confirm.execute(
            new ConfirmRecruiterEmailVerificationCommand(
                caller(principal), body == null ? null : body.token())));
  }

  @PostMapping(PATH + "/endorsements")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Avalar a un colega de mi empresa",
      description =
          "Solo quien está verificado por correo o por un operador, hasta 5 avales activos. Quien es"
              + " de otra empresa no existe para ti (`404`).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "Avalado.")
  @Errors
  public void endorse(Principal principal, @RequestBody EndorsementRequest body) {
    endorsements.execute(
        new EndorseRecruiterCommand(caller(principal), target(body.accountId()), false));
  }

  @DeleteMapping(PATH + "/endorsements/{accountId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Retirar mi aval",
      description = "El avalado queda en revisión de un operador; no se suspende.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "204", description = "Retirado.")
  @Errors
  public void revoke(Principal principal, @PathVariable String accountId) {
    endorsements.execute(new EndorseRecruiterCommand(caller(principal), target(accountId), true));
  }

  /** Las respuestas de error que comparten estas operaciones. */
  @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @ApiResponse(
      responseCode = "400",
      description =
          "Un dato no es válido (`VALIDATION_FAILED`: `ALREADY_VERIFIED`, `NO_COMPANY`, `NO_DOMAINS`, `INVALID`, `WRONG_DOMAIN`, `TOO_MANY`, `SELF`, `NOT_ENDORSABLE`, `LIMIT_REACHED`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "403",
      description = "La cuenta no es reclutadora o no puede hacer esto (`FORBIDDEN_CAPABILITY`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "404",
      description = "La función está apagada, la ficha o el colega no valen (sin decir cuál).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "503",
      description = "No hay proveedor de correo (`UPSTREAM_UNAVAILABLE`).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @interface Errors {}
}
