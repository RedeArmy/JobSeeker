package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesQuery;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.GetNotificationPreferencesUseCase;
import com.usac.jobseeker.auth.application.usecase.getnotificationpreferences.NotificationPreference;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceCommand;
import com.usac.jobseeker.auth.application.usecase.setnotificationpreference.SetNotificationPreferenceUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Mis preferencias de correo (ADR-0022, decisión 7). Siempre de la cuenta del token. */
@RestController
@Tag(name = "auth", description = "Cuenta y capacidades.")
public class NotificationPreferencesController {

  private static final String ERROR_ENVELOPE = "#/components/schemas/ErrorEnvelope";

  private final GetNotificationPreferencesUseCase get;
  private final SetNotificationPreferenceUseCase set;

  public NotificationPreferencesController(
      GetNotificationPreferencesUseCase get, SetNotificationPreferenceUseCase set) {
    this.get = get;
    this.set = set;
  }

  /** Una categoría de correo. */
  @Schema(name = "NotificationPreference", description = "Una categoría de correo y su estado.")
  public record PreferenceResponse(
      @Schema(description = "`ACCOUNT`, `INVITATIONS`, `APPLICATIONS` o `JOB_ALERTS`.")
          String category,
      @Schema(description = "Falso si la persona apagó los correos de esta categoría.")
          boolean enabled) {}

  /** El cuerpo de la petición. */
  @Schema(name = "SetNotificationPreference", description = "Encender o apagar una categoría.")
  public record SetRequest(boolean enabled) {}

  @GetMapping("/api/v1/me/notification-preferences")
  @Operation(
      summary = "Mis preferencias de correo",
      description =
          "Todas las categorías, con lo que la persona eligió; sin elección están activas. Los"
              + " avisos que cambian lo que la persona puede hacer en su cuenta se envían siempre.",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Las categorías y su estado.")
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public List<PreferenceResponse> list(Principal principal) {
    return get.execute(new GetNotificationPreferencesQuery(caller(principal))).stream()
        .map(NotificationPreferencesController::view)
        .toList();
  }

  @PutMapping("/api/v1/me/notification-preferences/{category}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Encender o apagar los correos de una categoría",
      security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "204", description = "La preferencia quedó como se pidió.")
  @ApiResponse(
      responseCode = "400",
      description = "`VALIDATION_FAILED`: la categoría no existe.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "401",
      description = "Falta el token, o no vale (firma, vigencia, audiencia o tipo).",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  @ApiResponse(
      responseCode = "429",
      description = "Se superó el límite de peticiones; reintentar tras `Retry-After`.",
      content = @Content(schema = @Schema(ref = ERROR_ENVELOPE)))
  public void change(
      Principal principal, @PathVariable String category, @RequestBody SetRequest request) {
    set.execute(
        new SetNotificationPreferenceCommand(caller(principal), category, request.enabled()));
  }

  private static PreferenceResponse view(NotificationPreference preference) {
    return new PreferenceResponse(preference.category(), preference.enabled());
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
