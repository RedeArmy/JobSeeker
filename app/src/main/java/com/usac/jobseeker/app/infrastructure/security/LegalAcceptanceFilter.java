package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceQuery;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceUseCase;
import com.usac.jobseeker.common.domain.model.Actor;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Exige haber aceptado los documentos legales vigentes antes de usar la plataforma (TD-052). Va
 * después del {@link ActorFilter}: solo actúa sobre una cuenta ya resuelta. En la web lleva a la
 * pantalla de aceptación; en la API responde `403 LEGAL_ACCEPTANCE_REQUIRED`, porque se aceptan en
 * la web.
 *
 * <p>Quedan siempre abiertas la propia pantalla, cerrar sesión y pedir la eliminación: quien no
 * acepta debe poder irse (BR-DATA-02). Sin documentos exigidos no hace nada.
 */
public final class LegalAcceptanceFilter extends OncePerRequestFilter {

  /** La pantalla de aceptación: una ruta de esta aplicación, la misma que sirve `auth`. */
  private static final String ACCEPTANCE_SCREEN = "/app/legal/acceptance";

  private static final Set<String> ALWAYS_OPEN =
      Set.of(
          ACCEPTANCE_SCREEN, "/app/logout", "/app/account/deletion", "/api/v1/me/deletion-request");

  private final CheckLegalAcceptanceUseCase check;
  private final boolean browser;

  /**
   * @param browser `true` en la cadena web (redirige), `false` en la API (responde 403)
   */
  public LegalAcceptanceFilter(CheckLegalAcceptanceUseCase check, boolean browser) {
    this.check = check;
    this.browser = browser;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<Actor> actor = CurrentActor.from(request);
    if (actor.isEmpty()
        || ALWAYS_OPEN.contains(request.getRequestURI())
        || check.execute(new CheckLegalAcceptanceQuery(actor.get().id())).isEmpty()) {
      chain.doFilter(request, response);
      return;
    }
    if (!browser) {
      ErrorEnvelope.write(
          request,
          response,
          HttpServletResponse.SC_FORBIDDEN,
          "LEGAL_ACCEPTANCE_REQUIRED",
          "Acepta en la web los términos y la política de privacidad vigentes para continuar.");
    } else if (Boolean.parseBoolean(request.getHeader("HX-Request"))) {
      // Un fragmento HTMX no puede mostrar la pantalla entera: se pide navegar a ella.
      response.setHeader("HX-Redirect", ACCEPTANCE_SCREEN);
      ErrorEnvelope.write(
          request,
          response,
          HttpServletResponse.SC_FORBIDDEN,
          "LEGAL_ACCEPTANCE_REQUIRED",
          "Acepta los documentos vigentes para continuar.");
    } else {
      response.sendRedirect(request.getContextPath() + ACCEPTANCE_SCREEN);
    }
  }
}
