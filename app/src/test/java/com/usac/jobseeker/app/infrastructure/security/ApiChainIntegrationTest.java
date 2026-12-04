package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Base de las pruebas de la cadena Bearer de la API (ADR-0020, superficie B), un solo contexto para
 * todas (TD-017). Además del emisor compartido trae lo que solo notan estas pruebas: rutas de
 * prueba que hacen visible a quién ve la aplicación (no existen en producción), un tiempo de
 * lectura corto ante el emisor y un origen CORS permitido (el MVP lo deja vacío; un origen que no
 * sea ese se sigue rechazando). Las audiencias propias no van aquí: configurarlas deja de aceptar
 * el `client_id`, que es justo lo que la cadena por defecto necesita, así que la prueba que las
 * configura tiene su propio contexto.
 */
@Import({InfrastructureTestConfiguration.class, ApiChainIntegrationTest.TestEndpoints.class})
abstract class ApiChainIntegrationTest extends SharedIssuerIntegrationTest {

  static final String ALLOWED_ORIGIN = "https://app.ejemplo.test";

  @DynamicPropertySource
  static void apiChainProperties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.auth.clavaris.read-timeout", () -> "1s");
    registry.add("jobseeker.auth.api.allowed-origins", () -> ALLOWED_ORIGIN);
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TestEndpoints {
    @Bean
    ProbeController probeController() {
      return new ProbeController();
    }
  }

  @RestController
  @TestComponent
  static class ProbeController {

    @GetMapping("/api/v1/test/whoami")
    Map<String, Object> whoAmI(HttpServletRequest request) {
      var actor = CurrentActor.from(request).orElseThrow();
      return Map.of(
          "id",
          actor.id().toString(),
          "capabilities",
          actor.capabilities().stream().map(Enum::name).sorted().toList());
    }

    @PostMapping("/api/v1/test/echo")
    Map<String, Object> echo(HttpServletRequest request) {
      return Map.of("ok", CurrentActor.from(request).isPresent());
    }

    @GetMapping("/api/v1/test/ping")
    Map<String, Object> ping(HttpServletRequest request) {
      return Map.of("ok", CurrentActor.from(request).isPresent());
    }
  }
}
