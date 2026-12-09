package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.app.infrastructure.ratelimit.RateLimitFilters;
import com.usac.jobseeker.app.infrastructure.security.api.ApiAvailabilityFilter;
import com.usac.jobseeker.app.infrastructure.security.api.ApiConfiguration;
import com.usac.jobseeker.app.infrastructure.security.api.BearerAuthenticationEntryPoint;
import com.usac.jobseeker.app.infrastructure.security.liveness.LivenessCoordinator;
import com.usac.jobseeker.app.infrastructure.security.liveness.LivenessFilter;
import com.usac.jobseeker.app.infrastructure.security.liveness.LivenessStore;
import com.usac.jobseeker.app.infrastructure.security.liveness.RefreshTokenClient;
import com.usac.jobseeker.app.infrastructure.security.liveness.RevokingLogoutHandler;
import com.usac.jobseeker.app.infrastructure.security.webhook.ClavarisWebhookFilter;
import com.usac.jobseeker.app.infrastructure.security.webhook.WebhookProperties;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.checklegalacceptance.CheckLegalAcceptanceUseCase;
import com.usac.jobseeker.auth.application.usecase.handleclavariswebhook.HandleClavarisWebhookUseCase;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.recordaccountcontact.RecordAccountContactUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * Las tres cadenas de seguridad del único desplegable (ADR-0020), de más a menos específica:
 *
 * <ol>
 *   <li>`/api/v1/webhooks/clavaris`: sin sesión ni Bearer; la autenticidad la dará solo la firma
 *       (sub-paso 4.5). Hasta entonces rechaza todo.
 *   <li>`/api/v1/**`: API sin estado con Bearer de Clavaris (sub-paso 4.4).
 *   <li>El resto: web con sesión en Redis y CSRF tras un login OIDC con Clavaris.
 * </ol>
 *
 * La cadena C nace cerrada: ninguna ruta queda abierta por omisión mientras no se implemente. Todo
 * lo no declarado en la cadena web también se rechaza, y toda ruta de la API exige un Bearer
 * válido.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
  ClavarisProperties.class,
  SessionProperties.class,
  WebhookProperties.class
})
class SecurityConfiguration {

  private static final String[] DOCS_PATHS = {
    "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
  };

  private static final String SIGN_IN_REQUIRED_PATH = "/?continuar";

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  ClientRegistrationRepository clientRegistrationRepository(
      ClavarisProperties clavaris, Clock clock) {
    return new LazyClavarisClientRegistrationRepository(clavaris, clock);
  }

  // Antes que Spring Security (orden -100): el traceId debe existir también para sus respuestas.
  @Bean
  FilterRegistrationBean<TraceIdFilter> traceIdFilter() {
    FilterRegistrationBean<TraceIdFilter> registration =
        new FilterRegistrationBean<>(new TraceIdFilter());
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  @Bean
  @Order(1)
  SecurityFilterChain webhookChain(
      HttpSecurity http,
      HandleClavarisWebhookUseCase handleWebhook,
      WebhookProperties webhook,
      MeterRegistry meters,
      Clock clock,
      RateLimitFilters rateLimits) {
    // La autenticidad la da solo la firma HMAC del filtro, que además responde: no hay sesión,
    // Bearer ni CSRF. El filtro no es un bean para que no se registre también fuera de esta cadena.
    ClavarisWebhookFilter filter = new ClavarisWebhookFilter(handleWebhook, webhook, meters, clock);
    http.addFilterBefore(filter, AuthorizationFilter.class);
    // Límite por IP antes que nada: quien no sabe firmar no gasta ni la lectura del cuerpo.
    http.addFilterBefore(rateLimits.beforeAuthentication(), ClavarisWebhookFilter.class);
    return closedStatelessChain(http, ClavarisWebhookFilter.PATH);
  }

  /**
   * Superficie B (ADR-0020): la API JSON con Bearer de Clavaris. Sin estado, sin cookie y sin CSRF;
   * la identidad sale del token (firma, emisor, vigencia, audiencia y tipo) y la autoridad, de la
   * base local en cada petición, nunca de los claims.
   */
  @Bean
  @Order(2)
  SecurityFilterChain apiChain(
      HttpSecurity http,
      JwtDecoder jwtDecoder,
      @Qualifier(ApiConfiguration.CORS_SOURCE) CorsConfigurationSource cors,
      ProvisionAccountUseCase provisionAccount,
      ResolveActorUseCase resolveActor,
      CheckLegalAcceptanceUseCase legal,
      ClavarisProperties clavaris,
      RateLimitFilters rateLimits) {
    // Los Bearer no traen autoridades de negocio: las capacidades las decide la cuenta local
    // (NFR-SEC-03, BR-ACCT-04), así que no se convierten los `scope` en roles.
    JwtAuthenticationConverter noAuthorities = new JwtAuthenticationConverter();
    noAuthorities.setJwtGrantedAuthoritiesConverter(jwt -> List.of());

    http.securityMatcher("/api/v1/**")
        // S4502: sin cookie de sesión ni otra credencial ambiental que un sitio ajeno pueda
        // reutilizar, no hay nada que proteger de CSRF.
        .csrf(csrf -> csrf.disable()) // NOSONAR
        .cors(c -> c.configurationSource(cors))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a.anyRequest().authenticated())
        .oauth2ResourceServer(
            resource ->
                resource
                    .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(noAuthorities))
                    .authenticationEntryPoint(new BearerAuthenticationEntryPoint())
                    .accessDeniedHandler(accessDenied()))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(new BearerAuthenticationEntryPoint())
                    .accessDeniedHandler(accessDenied()))
        .addFilterBefore(
            new ApiAvailabilityFilter(clavaris.retryAfterFailure()),
            BearerTokenAuthenticationFilter.class)
        .addFilterAfter(
            new ActorFilter(
                resolveActor, provisionAccount, JwtAuthenticationToken.class::isInstance, Set.of()),
            BearerTokenAuthenticationFilter.class)
        // Límite por cuenta: ya se sabe quién llama (ADR-0011).
        .addFilterAfter(rateLimits.afterAuthentication(), ActorFilter.class)
        // TD-052: los documentos legales vigentes, en cuanto se sabe quién llama.
        .addFilterAfter(new LegalAcceptanceFilter(legal, false), ActorFilter.class);
    return http.build();
  }

  private static SecurityFilterChain closedStatelessChain(HttpSecurity http, String pattern) {
    http.securityMatcher(pattern)
        // S4502: la cadena es sin estado y solo acepta Bearer o firma, sin cookie de sesión ni otra
        // credencial ambiental que un sitio ajeno pueda reutilizar: no hay nada que proteger de
        // CSRF.
        .csrf(csrf -> csrf.disable()) // NOSONAR
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a.anyRequest().denyAll())
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(bearerEntryPoint()).accessDeniedHandler(accessDenied()));
    return http.build();
  }

  @Bean
  @Order(3)
  SecurityFilterChain webChain(
      HttpSecurity http,
      ClientRegistrationRepository clients,
      ProvisionAccountUseCase provisionAccount,
      CancelAccountDeletionUseCase cancelDeletion,
      RecordAccountContactUseCase recordContact,
      CheckLegalAcceptanceUseCase legal,
      ResolveActorUseCase resolveActor,
      SessionProperties session,
      ClavarisProperties clavaris,
      Clock clock,
      OAuth2AuthorizedClientRepository authorizedClients,
      LivenessCoordinator liveness,
      LivenessStore livenessStore,
      RefreshTokenClient refreshTokens,
      RateLimitFilters rateLimits,
      @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsEnabled) {
    // PKCE (S256) explícito: no se depende de un valor por defecto de la biblioteca (ADR-0020,
    // regla 10).
    DefaultOAuth2AuthorizationRequestResolver authorizationRequests =
        new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
    authorizationRequests.setAuthorizationRequestCustomizer(
        OAuth2AuthorizationRequestCustomizers.withPkce());

    // Cierre: primero se revoca el refresh token (necesita la sesión viva) y luego se redirige al
    // fin de sesión de Clavaris, pidiéndole volver a la portada; sin ese endpoint, o con Clavaris
    // sin resolver, va a `/` directamente. La dirección de vuelta debe estar registrada en el
    // cliente de Clavaris: si no, responde 400.
    OidcClientInitiatedLogoutSuccessHandler logoutSuccess =
        new OidcClientInitiatedLogoutSuccessHandler(clients);
    logoutSuccess.setPostLogoutRedirectUri("{baseUrl}/");
    logoutSuccess.setDefaultTargetUrl("/");

    http.authorizeHttpRequests(
            a -> {
              // El spec solo se sirve donde springdoc está encendido (dev, ADR-0010); apagado la
              // ruta no existe y, además, cae en `denyAll`.
              if (apiDocsEnabled) {
                a.requestMatchers(DOCS_PATHS).permitAll();
              }
              // TD-067: el puerto de gestión comparte esta cadena (verificado), así que el permiso
              // sigue aquí; lo que impide leerlo por el puerto de la aplicación es que los
              // endpoints
              // solo existen en el puerto de gestión (`ManagementPortIntegrationTest`).
              a.requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                  .permitAll()
                  .requestMatchers("/css/**", "/js/**", "/favicon.ico", "/error")
                  .permitAll()
                  // La portada y el salto al registro son para quien aún no tiene sesión; los
                  // créditos (atribución de ESCO, ADR-0019 D1) son públicos como la portada.
                  .requestMatchers("/", "/registro", "/creditos")
                  .permitAll()
                  // La baja de un clic del correo (ADR-0022): la ficha firmada es la autorización.
                  .requestMatchers("/notificaciones/baja")
                  .permitAll()
                  .requestMatchers("/app/**")
                  .authenticated()
                  // Lo no declarado se rechaza: una ruta nueva exige decidir su acceso.
                  .anyRequest()
                  .denyAll();
            })
        .oauth2Login(
            login ->
                login
                    .authorizationEndpoint(
                        e -> e.authorizationRequestResolver(authorizationRequests))
                    // El refresh token va cifrado a Redis, no en claro en la sesión (regla 3).
                    .authorizedClientRepository(authorizedClients)
                    .successHandler(
                        new AccountProvisioningSuccessHandler(
                            provisionAccount, cancelDeletion, recordContact, clock)))
        .logout(
            logout ->
                logout
                    .logoutUrl("/app/logout")
                    .addLogoutHandler(new RevokingLogoutHandler(livenessStore, refreshTokens))
                    .logoutSuccessHandler(logoutSuccess))
        // La baja del correo no lleva token CSRF: la hace un cliente de correo sin sesión (RFC
        // 8058)
        // y la ficha firmada del enlace es la autorización (ADR-0022, decisión 6). Solo se exime
        // esa ruta, que no usa la sesión y solo permite la baja de quien trae su propia ficha.
        .csrf(csrf -> csrf.ignoringRequestMatchers("/notificaciones/baja")) // NOSONAR (S4502)
        .headers(WebHeaders::apply)
        .requestCache(c -> c.requestCache(pagesToReturnTo()))
        .exceptionHandling(
            e -> e.authenticationEntryPoint(webEntryPoint()).accessDeniedHandler(accessDenied()))
        .addFilterBefore(
            new AbsoluteSessionTimeoutFilter(session.absoluteTimeout(), clock),
            SecurityContextHolderFilter.class)
        // Límite por IP del inicio y el callback del login, antes de tocar nada más (ADR-0011).
        .addFilterBefore(rateLimits.beforeAuthentication(), AbsoluteSessionTimeoutFilter.class)
        // Antes del redirect a Clavaris: sin registro (Clavaris caído o sin configurar) responde
        // 503 y no 500.
        .addFilterBefore(
            new IdentityProviderAvailabilityFilter(clients, clavaris.retryAfterFailure()),
            OAuth2AuthorizationRequestRedirectFilter.class)
        // Antes del filtro anónimo: si la sesión ya no la respalda Clavaris se limpia el contexto y
        // la petición sigue como anónima, hacia el login.
        .addFilterBefore(
            new LivenessFilter(liveness, livenessStore), AnonymousAuthenticationFilter.class)
        .addFilterAfter(
            new ActorFilter(
                resolveActor,
                provisionAccount,
                OAuth2AuthenticationToken.class::isInstance,
                Set.of("/app/logout")),
            AnonymousAuthenticationFilter.class)
        .addFilterAfter(rateLimits.afterAuthentication(), ActorFilter.class)
        .addFilterAfter(new LegalAcceptanceFilter(legal, true), ActorFilter.class);
    return http.build();
  }

  /**
   * Solo se vuelve, tras iniciar sesión, a una página que se pueda abrir: nunca a un envío ni a un
   * fragmento de HTMX, que se mostraría suelto.
   */
  static RequestCache pagesToReturnTo() {
    HttpSessionRequestCache cache = new HttpSessionRequestCache();
    // Quien llega sin sesión no tiene dónde guardarla: hay que permitir crearla (acotada por el
    // límite por IP, ADR-0011), o la página pedida se pierde.
    cache.setCreateSessionAllowed(true);
    cache.setRequestMatcher(
        request ->
            "GET".equals(request.getMethod())
                && !isHtmx(request)
                && request.getRequestURI().startsWith(request.getContextPath() + "/app/"));
    return cache;
  }

  /**
   * Sin sesión se va a la portada y no al login de Clavaris, que no ofrece crear una cuenta
   * (ADR-0020, enmienda 1). HTMX: 401 con `HX-Redirect`, para no incrustar la portada en un
   * fragmento.
   */
  private static AuthenticationEntryPoint webEntryPoint() {
    return (request, response, exception) -> {
      String landing = request.getContextPath() + SIGN_IN_REQUIRED_PATH;
      if (isHtmx(request)) {
        response.setHeader("HX-Redirect", landing);
        ErrorEnvelope.write(
            request,
            response,
            HttpStatus.UNAUTHORIZED.value(),
            "AUTHENTICATION_REQUIRED",
            "Inicia sesión para continuar.");
      } else {
        response.sendRedirect(landing);
      }
    };
  }

  private static boolean isHtmx(HttpServletRequest request) {
    return Boolean.parseBoolean(request.getHeader("HX-Request"));
  }

  private static AuthenticationEntryPoint bearerEntryPoint() {
    return (request, response, exception) -> {
      response.setHeader("WWW-Authenticate", "Bearer");
      ErrorEnvelope.write(
          request,
          response,
          HttpStatus.UNAUTHORIZED.value(),
          "AUTHENTICATION_REQUIRED",
          "Se requiere autenticación.");
    };
  }

  private static AccessDeniedHandler accessDenied() {
    return (request, response, exception) -> {
      if (exception instanceof CsrfException) {
        ErrorEnvelope.write(
            request,
            response,
            HttpStatus.FORBIDDEN.value(),
            "CSRF_TOKEN_INVALID",
            "El token CSRF falta o no es válido.");
      } else {
        ErrorEnvelope.write(
            request,
            response,
            HttpStatus.FORBIDDEN.value(),
            "ACCESS_DENIED",
            "No tienes permiso para esta operación.");
      }
    };
  }

  /** Cabeceras de seguridad de la cadena web (ADR-0020). */
  static final class WebHeaders {

    // CSP estricta sin `unsafe-inline`: HTMX se sirve desde /js y sin `eval`, y no hay estilos ni
    // scripts en línea.
    static final String CSP =
        "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    private WebHeaders() {}

    static void apply(HeadersConfigurer<HttpSecurity> headers) {
      headers
          .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
          .httpStrictTransportSecurity(
              hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
          .referrerPolicy(
              referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
          .frameOptions(frame -> frame.deny())
          .permissionsPolicyHeader(
              policy -> policy.policy("camera=(), microphone=(), geolocation=()"));
    }
  }
}
