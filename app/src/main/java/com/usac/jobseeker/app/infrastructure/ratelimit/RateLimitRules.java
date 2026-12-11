package com.usac.jobseeker.app.infrastructure.ratelimit;

import com.usac.jobseeker.app.infrastructure.security.webhook.ClavarisWebhookFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Qué política se aplica a una petición (ADR-0011). Es un único selector transversal y no una
 * anotación por endpoint: un endpoint nuevo queda limitado sin que nadie se acuerde de pedirlo, y
 * lo único que hay que decidir es si es de lectura o de escritura.
 */
final class RateLimitRules {

  static final String LOGIN = "login";
  static final String WEBHOOK = "webhook";
  static final String WRITE = "write";
  static final String READ = "read";
  static final String SUGGESTIONS = "suggestions";
  static final String SEARCH = "search";
  static final String EXPORT = "export";
  static final String UNSUBSCRIBE = "unsubscribe";
  static final String UPLOAD = "upload";
  static final String REPORT = "report";
  static final String GENERATE = "generate";

  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

  private RateLimitRules() {}

  /**
   * La política de la petición, o vacío si no se limita: los endpoints operativos (sondeos de salud
   * y Prometheus, que no son tráfico de cliente) y los recursos estáticos.
   */
  static Optional<String> policyFor(HttpServletRequest request) {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    if (isExempt(path)) {
      return Optional.empty();
    }
    if (path.startsWith("/oauth2/authorization/") || path.startsWith("/login/oauth2/code/")) {
      return Optional.of(LOGIN);
    }
    // La baja del correo es pública y sin sesión: se limita por IP (ADR-0022).
    if (path.equals("/notificaciones/baja")) {
      return Optional.of(UNSUBSCRIBE);
    }
    if (path.equals(ClavarisWebhookFilter.PATH)) {
      return Optional.of(WEBHOOK);
    }
    // Los sugeridos son la superficie más sensible al raspado de datos de candidatos (amenaza
    // T-N1):
    // tienen su propio cubo, más estricto que el de lectura, además de la cuota de perfiles únicos.
    // La pantalla es la misma superficie que la API y comparte su cubo.
    if (isSuggestions(path)) {
      return Optional.of(SUGGESTIONS);
    }
    // Denunciar tiene su propio cubo: una denuncia consume tiempo de un operador (REQ-P-05).
    if (isReport(request, path)) {
      return Optional.of(REPORT);
    }
    // Generar un CV en PDF cuesta CPU y memoria (ADR-0006): tiene su propio cubo, por cuenta.
    if (isGeneration(path)) {
      return Optional.of(GENERATE);
    }
    // Exportar los datos lee toda la cuenta y sus archivos (REQ-C-05).
    if (isExport(request, path)) {
      return Optional.of(EXPORT);
    }
    // Cada búsqueda con texto puede costar una llamada al modelo (ADR-0023): tiene su propio cubo.
    if (isSearch(request, path)) {
      return Optional.of(SEARCH);
    }
    // Toda subida de archivo tiene su propio cubo (ADR-0021 §4): cuesta un escaneo antivirus y
    // almacenamiento. Se reconoce por el tipo de contenido, así una subida nueva queda limitada sin
    // añadir su ruta aquí.
    String contentType = request.getContentType();
    if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
      return Optional.of(UPLOAD);
    }
    return Optional.of(SAFE_METHODS.contains(request.getMethod()) ? READ : WRITE);
  }

  private static boolean isSuggestions(String path) {
    return path.endsWith("/suggestions")
        && (path.startsWith("/api/v1/matching/jobs/") || path.startsWith("/app/jobs/"));
  }

  private static boolean isReport(HttpServletRequest request, String path) {
    return path.equals("/api/v1/moderation/reports") && "POST".equals(request.getMethod());
  }

  private static boolean isGeneration(String path) {
    return path.endsWith("/cv/generated")
        || path.equals("/app/candidate-cv/generated")
        || path.endsWith("/branded-cv");
  }

  private static boolean isExport(HttpServletRequest request, String path) {
    return path.equals("/api/v1/me/export")
        || (path.equals("/app/account/export") && "POST".equals(request.getMethod()));
  }

  // En la web es el listado con algo que buscar; sin ello es una lectura corriente.
  private static boolean isSearch(HttpServletRequest request, String path) {
    if (path.equals("/api/v1/job/postings/search")) {
      return true;
    }
    // Solo el GET: el POST de la misma ruta crea una vacante.
    boolean listing = path.equals("/app/jobs") && "GET".equals(request.getMethod());
    String text = listing ? request.getParameter("q") : null;
    return text != null && !text.isBlank();
  }

  private static boolean isExempt(String path) {
    return path.startsWith("/actuator/")
        || path.startsWith("/css/")
        || path.startsWith("/js/")
        || path.startsWith("/img/")
        || path.equals("/favicon.ico")
        || path.equals("/error");
  }
}
